package com.mavmavcat.domkredit.rail;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.ModItems;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.food.Spoilage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class CityLife {
    private static final String TAG = "Штайнбург";
    static final int EXCHANGE_SLOT = 1000;
    static final int MARKET_SLOT = 1001;
    static final int CLERK_SLOT = 1010;
    static final int TAXI_SLOT = 1011;
    static final double[][] STALLS = new double[][]{{9.5, 161.5}, {-14.5, 161.5}, {17.5, 171.5}, {-14.5, 181.5}};
    public static final String[] TAXI_NAMES = new String[]{"Вокзал", "Рыночная площадь", "Ратуша", "Церковь", "Набережная", "Мой дом"};
    static final int TAXI_HOME = 5;
    private static final double[][] TAXI_TO = new double[][]{{12.0, 52.0}, {0.0, 146.0}, {0.0, 188.0}, {70.0, 188.0}, {20.0, 262.0}};
    private static final Map<Integer, UUID> NPCS = new HashMap<>();
    private static final Map<UUID, int[]> JOBS = new HashMap<>();
    private static CityLife.Frame frame;
    private static RailRoute frameOf;
    private static List<CityPlan.Parcel> homes;
    private static final String[] JOB_TITLE = new String[]{
        "торгую на рынке", "работаю на вокзале", "служу в ратуше", "держу лавку на нашей улице", "служу при церкви", "рыбачу на набережной"
    };
    private static final Map<Integer, double[]> STROLL = new HashMap<>();
    private static final Map<Integer, Long> PAUSE = new HashMap<>();
    private static final double[][] POI = new double[][]{
        {-18.0, 56.0},
        {18.0, 64.0},
        {0.0, 90.0},
        {0.0, 120.0},
        {-16.0, 160.0},
        {16.0, 178.0},
        {70.0, 186.0},
        {-60.0, 262.0},
        {0.0, 262.0},
        {60.0, 262.0},
        {2.0, 140.0},
        {-2.0, 108.0}
    };

    private CityLife() {
    }

    static CityLife.Frame frame() {
        RailLine l = RailService.line();
        if (l == null) {
            return null;
        }

        if (frameOf != l.route) {
            RailRoute r = l.route;
            RailRoute.Stop end = r.stops[r.stops.length - 1];
            double[] c = r.at(end.s());
            double[] f = r.dir(end.s());
            frame = new CityLife.Frame(c[0], c[2], f[0], f[1], RailBuilder.platTop(c[1]) + 1);
            frameOf = r;
        }

        return frame;
    }

    public static Vec3 point(double a, double w, double dy) {
        CityLife.Frame f = frame();
        return f == null ? null : f.world(a, w, dy);
    }

    public static boolean inCity(Entity e) {
        CityLife.Frame f = frame();
        if (f != null && e.level() == e.level().getServer().overworld()) {
            double[] aw = f.local(e.getX(), e.getZ());
            return CityBuilder.core((int)Math.floor(aw[0]), (int)Math.floor(aw[1]));
        } else {
            return false;
        }
    }

    private static List<CityPlan.Parcel> homes() {
        if (homes == null) {
            homes = new ArrayList<>();

            for (CityPlan.Parcel p : CityBuilder.PLAN.parcels) {
                if (p.kind() == 0 && p.w0() > 0) {
                    homes.add(p);
                }
            }
        }

        return homes;
    }

    static CityPlan.Parcel home(int i) {
        List<CityPlan.Parcel> h = homes();
        return h.get(Math.floorMod(i * 37 + 11, h.size()));
    }

    static double[] door(CityPlan.Parcel p, boolean inside) {
        return cell(p, inside ? 3 : 0);
    }

    static double[] cell(CityPlan.Parcel p, int t) {
        boolean alongFront = p.front() >= 2;
        int width = alongFront ? p.a1() - p.a0() + 1 : p.w1() - p.w0() + 1;
        double u = width / 2 + 0.5;

        return switch (p.front()) {
            case 0 -> new double[]{p.a0() + t + 0.5, p.w0() + u};
            case 1 -> new double[]{p.a1() - t + 0.5, p.w0() + u};
            case 2 -> new double[]{p.a0() + u, p.w0() + t + 0.5};
            default -> new double[]{p.a0() + u, p.w1() - t + 0.5};
        };
    }

    static double[] work(int i) {
        int k = i % JOB_TITLE.length;
        double j = i * 7 % 9 - 4;

        return switch (k) {
            case 0 -> new double[]{STALLS[i % STALLS.length][0], STALLS[i % STALLS.length][1] - 3.0, 0.0};
            case 1 -> new double[]{j * 3.0, 27.0, 1.0};
            case 2 -> new double[]{j, 202.0, 1.0};
            case 3 -> {
                for (CityPlan.Parcel p : CityBuilder.PLAN.parcels) {
                    if (p.kind() == 1 && Math.floorMod(p.id() + i, 3) == 0) {
                        double[] d = door(p, false);
                        yield new double[]{d[0], d[1], 0.0};
                    }
                }

                yield new double[]{0.0, 120.0, 0.0};
            }
            case 4 -> new double[]{70.0 + j, 189.0, 0.0};
            default -> new double[]{-40 + i * 6 % 80, 261.0, 0.0};
        };
    }

    static double[] leisure(int i) {
        double j = i * 5 % 11 - 5;

        return switch (i % 3) {
            case 0 -> new double[]{j * 2.0, 58.0, 0.0};
            case 1 -> new double[]{-30 + i * 9 % 60, 262.0, 0.0};
            default -> new double[]{j * 3.0, 146.0, 0.0};
        };
    }

    static int phase(int i, long day) {
        long t = Math.floorMod(day - i * 90L, 24000);
        if (t < 1500L) {
            return 0;
        } else if (t < 10000L) {
            return 1;
        } else if (t < 12500L) {
            return 2;
        } else {
            return t < 13500L ? 0 : 3;
        }
    }

    static double[] target(int i, long day) {
        return switch (phase(i, day)) {
            case 0 -> {
                double[] d = door(home(i), false);
                yield new double[]{d[0], d[1], 0.0};
            }
            case 1 -> work(i);
            case 2 -> leisure(i);
            default -> {
                double[] d = door(home(i), true);
                yield new double[]{d[0], d[1], 1.0};
            }
        };
    }

    static String name(int i) {
        String[] names = RailConfig.get().cityNames;
        if (names.length == 0) {
            return "Житель";
        }

        if (i < names.length) {
            return names[i];
        }

        String a = names[i % names.length];
        String b = names[(i * 7 + 3) % names.length];
        int sa = a.indexOf(32);
        int sb = b.indexOf(32);
        return (sa > 0 ? a.substring(0, sa) : a) + " " + (sb > 0 ? b.substring(sb + 1) : b);
    }

    public static void tick(MinecraftServer server) {
        if (server.getTickCount() % 100 == 37) {
            power(server, false);
        }

        if (server.getTickCount() % 20 == 0) {
            CityLife.Frame f = frame();
            if (f != null) {
                ServerLevel level = server.overworld();
                boolean near = false;

                for (ServerPlayer p : level.players()) {
                    if (Math.abs(p.getX() - f.bx()) < 260.0 && Math.abs(p.getZ() - f.bz()) < 260.0 && p.isAlive()) {
                        near = true;
                        break;
                    }
                }

                Vec3 st = f.world(0.0, 30.0, 1.0);
                boolean built = RailNet.get(server).done.contains(ChunkPos.asLong((int)Math.floor(st.x) >> 4, (int)Math.floor(st.z) >> 4));
                if (near && built) {
                    RailConfig c = RailConfig.get();

                    for (int i = 0; i < c.cityResidents; i++) {
                        double[] t = target(i, level.getDayTime());
                        ensure(level, f, i, 0, i % 6, name(i), t);
                    }

                    ensure(level, f, 1000, 1, 6, c.cityStaff[0], new double[]{15.5, 11.5, 1.0});

                    for (int k = 0; k < STALLS.length; k++) {
                        ensure(level, f, 1001 + k, 2, 7 + k % 2, c.cityStaff[1 + k], new double[]{STALLS[k][0], STALLS[k][1], 0.0});
                    }

                    ensure(level, f, 1010, 3, 9, c.cityStaff[5], new double[]{0.5, 200.5, 1.0});
                    ensure(level, f, 1011, 4, 10, c.cityStaff[6], new double[]{12.5, 52.5, 0.0});
                    Country co = Country.get(server);
                    CityLife.CityGoods.factor = co.marketFactor;
                    String rate = String.format(Locale.ROOT, "%.3f|%.3f|%.3f", co.rate, co.yesterday, c.exchangeSpread);
                    String houses = housesInfo(server);

                    for (Entry<Integer, UUID> e : NPCS.entrySet()) {
                        if (level.getEntity(e.getValue()) instanceof CityNpcEntity npc) {
                            switch (npc.role()) {
                                case 1:
                                    npc.setInfo(rate);
                                    break;
                                case 2:
                                    npc.setInfo(
                                        e.getKey()
                                            - 1001
                                            + "|"
                                            + String.format(Locale.ROOT, "%.3f", co.rate)
                                            + "|"
                                            + c.cardCommission
                                            + "|"
                                            + String.format(Locale.ROOT, "%.3f", co.marketFactor)
                                    );
                                    break;
                                case 3:
                                    npc.setInfo(houses);
                                    break;
                                case 4:
                                    npc.setInfo(c.taxiFare + "|" + String.format(Locale.ROOT, "%.3f", co.rate) + "|" + c.cardCommission);
                            }
                        }
                    }
                } else {
                    clear(level);
                }
            }
        }
    }

    /**
     * Купленные дома в городе подключаются к электричеству, как дома Кредитограда: в доме есть генератор
     * (в старых мирах его ставим на место из планировки), он заправлен углём, провода протянуты к свету и технике.
     * Делаем это, когда дом загружен (хозяин или кто-то рядом), один раз на дом.
     */
    static void power(MinecraftServer server, boolean force) {
        CityLife.Frame f = frame();
        if (f == null || !com.mavmavcat.domkredit.house.Furniture.present()) {
            return;
        }

        Country co = Country.get(server);
        ServerLevel level = server.overworld();
        RailLine l = RailService.line();
        if (l == null) {
            return;
        }

        RailRoute r = l.route;
        double[] ef = r.dir(r.stops[r.stops.length - 1].s());
        Direction along = RailStations.cardinal(ef[0], ef[1]);
        Direction right = RailStations.cardinal(-ef[1], ef[0]);
        for (CityPlan.Parcel p : CityBuilder.PLAN.parcels) {
            UUID owner = co.owners.get(p.id());
            if (owner == null || co.powered.contains(p.id())) {
                continue;
            }

            double[] d = door(p, false);
            Vec3 dv = f.world(d[0], d[1], 0.0);
            boolean near = force;
            for (ServerPlayer pl : level.players()) {
                near |= pl.distanceToSqr(dv) < 96.0 * 96.0;
            }

            if (!near || !loaded(level, f, p)) {
                continue;
            }

            List<BlockPos> furniture = new ArrayList<>();
            boolean generator = false;
            BlockPos genAt = null;
            BlockState genState = null;
            for (int a = p.a0(); a <= p.a1(); a++) {
                for (int w = p.w0(); w <= p.w1(); w++) {
                    Vec3 v = f.world(a + 0.5, w + 0.5, 0.0);
                    for (int dy = 0; dy <= 24; dy++) {
                        BlockPos q = BlockPos.containing(v.x, f.g() + dy, v.z);
                        BlockState st = level.getBlockState(q);
                        if (com.mavmavcat.domkredit.house.Furniture.isFurniture(st)) {
                            furniture.add(q);
                            generator |= isGenerator(st);
                        } else if (genAt == null && st.isAir()) {
                            BlockState want = CityBuilder.interior(p, a, w, dy, along, right);
                            if (want != null && isGenerator(want)) {
                                genAt = q;
                                genState = want;
                            }
                        }
                    }
                }
            }

            if (!generator && genAt != null) {
                level.setBlock(genAt, genState, 3);
                furniture.add(genAt);
                generator = true;
            }

            int links = generator ? com.mavmavcat.domkredit.house.Furniture.wire(level, furniture) : 0;
            co.powered.add(p.id());
            co.setDirty();
            ServerPlayer op = server.getPlayerList().getPlayer(owner);
            if (op != null) {
                say(
                    op,
                    generator
                        ? CityPlan.title(p) + ": электричество подключено — генератор заправлен углём, к свету и технике протянуто проводов: " + links + "."
                        : CityPlan.title(p) + ": генератора в доме нет — поставьте свой и протяните провода гаечным ключом."
                );
            }
        }
    }

    private static boolean isGenerator(BlockState s) {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().endsWith("electricity_generator");
    }

    private static boolean loaded(ServerLevel level, CityLife.Frame f, CityPlan.Parcel p) {
        for (int a : new int[]{p.a0(), p.a1()}) {
            for (int w : new int[]{p.w0(), p.w1()}) {
                Vec3 v = f.world(a + 0.5, w + 0.5, 0.0);
                if (!level.hasChunkAt(BlockPos.containing(v))) {
                    return false;
                }
            }
        }

        return true;
    }

    private static void ensure(ServerLevel level, CityLife.Frame f, int slot, int role, int skin, String name, double[] at) {
        UUID id = NPCS.get(slot);
        if (id == null || !(level.getEntity(id) instanceof CityNpcEntity npc && npc.isAlive())) {
            double[] spot = at;
            if (role == 0 && at[2] < 0.5) {
                spot = near(level, f, at, 12.0, slot, level.getGameTime());
            }

            Vec3 p = f.world(spot[0], spot[1], spot[2]);
            if (level.hasChunkAt(BlockPos.containing(p))) {
                CityNpcEntity npc = ModEntities.CITY_NPC.create(level, EntitySpawnReason.EVENT);
                if (npc != null) {
                    npc.slot = slot;
                    npc.setup(role, skin, name);
                    npc.setPos(p.x, p.y, p.z);
                    npc.setYRot(level.random.nextFloat() * 360.0F);
                    level.addFreshEntity(npc);
                    NPCS.put(slot, npc.getUUID());
                }
            }
        }
    }

    private static void clear(ServerLevel level) {
        for (UUID id : NPCS.values()) {
            Entity e = level.getEntity(id);
            if (e != null) {
                e.discard();
            }
        }

        NPCS.clear();
    }

    static void replanned() {
        homes = null;
    }

    public static void reset() {
        STROLL.clear();
        PAUSE.clear();
        NPCS.clear();
        JOBS.clear();
        frame = null;
        frameOf = null;
        homes = null;
    }

    public static int population(MinecraftServer server) {
        int n = 0;

        for (UUID id : NPCS.values()) {
            if (server.overworld().getEntity(id) != null) {
                n++;
            }
        }

        return n;
    }

    public static CityNpcEntity debugNpc(MinecraftServer server, int slot) {
        UUID id = NPCS.get(slot);
        return id != null && server.overworld().getEntity(id) instanceof CityNpcEntity n ? n : null;
    }

    static void idle(CityNpcEntity npc) {
        if (npc.tickCount % 40 == 0 && npc.level() instanceof ServerLevel level) {
            CityLife.Frame f = frame();
            if (f == null || npc.slot < 0 || !NPCS.containsKey(npc.slot)) {
                npc.discard();
            } else if (npc.role() != 0) {
                double[] at = post(npc.slot);
                Vec3 t = f.world(at[0], at[1], at[2]);
                if (npc.position().distanceTo(t) > 1.2) {
                    npc.teleportTo(t.x, t.y, t.z);
                }
            } else {
                long now = level.getGameTime();
                long day = level.getDayTime();
                int i = npc.slot;
                int phase = phase(i, day);
                double[] goal = target(i, day);
                if (phase != 3) {
                    double[] st = STROLL.get(i);
                    Vec3 sp = st == null ? null : f.world(st[0], st[1], st[2]);
                    boolean reached = sp == null || npc.position().distanceTo(sp) < 2.2;
                    long pause = PAUSE.getOrDefault(i, 0L);
                    if (reached && now >= pause) {
                        st = i % 3 == 0 && phase != 0 ? poi(level, f, i, now) : near(level, f, goal, 7.0, i, now);
                        STROLL.put(i, st);
                        PAUSE.put(i, now + 20L * (4 + Math.floorMod(i * 31 + now / 40L, 10)));
                    } else if (reached) {
                        npc.getNavigation().stop();
                        return;
                    }

                    goal = st;
                }

                Vec3 t = f.world(goal[0], goal[1], goal[2]);
                double d = npc.position().distanceTo(t);
                if (d < 2.0) {
                    npc.getNavigation().stop();
                } else {
                    boolean watched = level.getNearestPlayer(npc, 24.0) != null || level.getNearestPlayer(t.x, t.y, t.z, 24.0, false) != null;
                    if (watched || !(d > 90.0) && !npc.getNavigation().isStuck()) {
                        if (npc.getNavigation().isDone() || npc.getNavigation().isStuck()) {
                            Vec3 step = t;
                            if (d > 28.0) {
                                Vec3 dir = t.subtract(npc.position()).normalize();
                                step = npc.position().add(dir.scale(24.0));
                                step = new Vec3(step.x, t.y, step.z);
                            }

                            npc.getNavigation().moveTo(step.x, step.y, step.z, 0.7);
                        }
                    } else {
                        npc.teleportTo(t.x, t.y, t.z);
                    }
                }
            }
        }
    }

    private static double[] near(ServerLevel level, CityLife.Frame f, double[] at, double r, int i, long now) {
        Random rng = new Random(i * 7919L + now / 20L);

        for (int k = 0; k < 10; k++) {
            double a = at[0] + (rng.nextDouble() * 2.0 - 1.0) * r;
            double w = at[1] + (rng.nextDouble() * 2.0 - 1.0) * r;
            if (street(level, f, a, w)) {
                return new double[]{a, w, 0.0};
            }
        }

        return new double[]{at[0], at[1], at[2]};
    }

    private static double[] poi(ServerLevel level, CityLife.Frame f, int i, long now) {
        double[] p = POI[Math.floorMod(i * 5 + (int)(now / 1200L), POI.length)];
        return near(level, f, new double[]{p[0], p[1], 0.0}, 4.0, i, now);
    }

    private static boolean street(ServerLevel level, CityLife.Frame f, double a, double w) {
        if (CityBuilder.PLAN.at((int)Math.floor(a), (int)Math.floor(w)) != null) {
            return false;
        }

        Vec3 v = f.world(a, w, 0.0);
        BlockPos p = BlockPos.containing(v);
        return !level.hasChunkAt(p)
            ? false
            : level.getBlockState(p).getCollisionShape(level, p).isEmpty()
                && level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty()
                && !level.getBlockState(p.below()).getCollisionShape(level, p.below()).isEmpty()
                && !level.getBlockState(p.below()).liquid();
    }

    static double[] post(int slot) {
        if (slot == 1000) {
            return new double[]{15.5, 11.5, 1.0};
        } else if (slot >= 1001 && slot < 1001 + STALLS.length) {
            double[] s = STALLS[slot - 1001];
            return new double[]{s[0], s[1], 0.0};
        } else {
            return slot == 1010 ? new double[]{0.5, 200.5, 1.0} : new double[]{12.5, 52.5, 0.0};
        }
    }

    static void talk(ServerPlayer p, CityNpcEntity npc) {
        long day = p.level().getDayTime();
        long hour = (day / 1000L + 6L) % 24L;
        String hello = hour < 11L ? "Доброе утро" : (hour < 18L ? "Добрый день" : "Добрый вечер");
        int i = npc.slot;

        String what = switch (phase(i, day)) {
            case 0 -> hour < 12L ? "Скоро на работу — я " + JOB_TITLE[i % JOB_TITLE.length].replaceFirst("^\\S+ ", "") : "Вот и домой пора.";
            case 1 -> "Я " + JOB_TITLE[i % JOB_TITLE.length] + ", сейчас как раз смена.";
            case 2 -> "Смена кончилась — гуляю, погода хорошая.";
            default -> "Поздно уже, иду спать.";
        };
        Country c = Country.get(p.level().getServer());
        RailConfig cfg = RailConfig.get();
        String rate = c.rate > c.yesterday + 0.005 ? "талер опять подорожал" : (c.rate < c.yesterday - 0.005 ? "талер чуть подешевел" : "курс стоит");
        npc.sayTo(p, hello + "! Я " + npc.name() + ". " + what + " А " + rate + ": " + Country.fmt(c.rate) + " меди за " + cfg.currency + ".");
    }

    public static void opened(ServerPlayer p, CityNpcEntity npc) {
        if (npc.role() == 2) {
            int stall = npc.slot - 1001;
            int[] job = JOBS.get(p.getUUID());
            if (job != null) {
                RailConfig c = RailConfig.get();
                if (job[2] == 0 && stall == job[0]) {
                    job[2] = 1;
                    say(p, "Посылка у вас. Несите её в палатку «" + CityLife.CityGoods.STALL[job[1]] + "».");
                } else if (job[2] == 1 && stall == job[1]) {
                    JOBS.remove(p.getUUID());
                    BankService.give(p, new ItemStack(ModItems.TALER, c.jobPay));
                    say(p, "Доставлено! Оплата: " + c.jobPay + " " + c.currency + ". Ещё работа — в ратуше.");
                    Travel.illegalWork(p);
                }
            }
        }
    }

    private static void say(ServerPlayer p, String text) {
        ModChat.send(p, Country.tag("Штайнбург", text));
    }

    private static CityNpcEntity nearRole(ServerPlayer p, int role) {
        for (CityNpcEntity n : p.level().getEntitiesOfClass(CityNpcEntity.class, p.getBoundingBox().inflate(6.0))) {
            if (n.role() == role) {
                return n;
            }
        }

        return null;
    }

    public static String exchange(ServerPlayer p, int amount, boolean sell) {
        if (nearRole(p, 1) == null) {
            return "Обменник далеко.";
        }

        if (sell && amount <= 0) {
            amount = BankService.count(p, ModItems.TALER);
        }

        return sell ? Country.sellTalers(p, amount) : Country.buyTalers(p, amount);
    }

    public static String marketBuy(ServerPlayer p, int stall, int item) {
        CityNpcEntity n = nearRole(p, 2);
        if (n == null || n.slot - 1001 != stall) {
            return "Торговца рядом нет.";
        }

        if (stall >= 0 && stall < CityLife.CityGoods.ITEMS.length && item >= 0 && item < CityLife.CityGoods.ITEMS[stall].length) {
            int price = CityLife.CityGoods.price(stall, item);
            String why = Country.pay(p, price);
            if (why != null) {
                return why;
            }

            ItemStack stack = new ItemStack(CityLife.CityGoods.ITEMS[stall][item]);
            Spoilage.stamp(stack, p.level().getGameTime());
            BankService.give(p, stack);
            say(p, n.name() + ": «" + CityLife.CityGoods.NAMES[stall][item] + " — пожалуйста! Заходите ещё.»");
            return null;
        } else {
            return "Нет такого товара.";
        }
    }

    public static String clerk(ServerPlayer p, int op, int arg) {
        if (nearRole(p, 3) == null) {
            return "Чиновник далеко.";
        }

        RailConfig c = RailConfig.get();
        if (op == 0) {
            // Подработку разносчиком по рынку (беготня за 14 т) закрыли: настоящая работа — на Бирже труда («Эльдария»).
            if (!JOBS.containsKey(p.getUUID())) {
                return "Подработки разносчиком больше нет — работа теперь на Бирже труда: кнопка выше или «Эльдария» в телефоне.";
            }

            if (JOBS.containsKey(p.getUUID())) {
                return "Сначала доставьте посылку, которую уже взяли.";
            }

            if (RailBorder.canWork(p) != null) {
                say(p, "Без рабочей визы работать запрещено: при проверке — штраф, повторно — депортация. Решайте сами.");
            }

            int from = p.getRandom().nextInt(STALLS.length);
            int to = (from + 1 + p.getRandom().nextInt(STALLS.length - 1)) % STALLS.length;
            JOBS.put(p.getUUID(), new int[]{from, to, 0});
            say(
                p,
                "Работа разносчиком: заберите посылку в палатке «"
                    + CityLife.CityGoods.STALL[from]
                    + "» на рынке и отнесите в «"
                    + CityLife.CityGoods.STALL[to]
                    + "». Оплата — "
                    + c.jobPay
                    + " "
                    + c.currency
                    + "."
            );
            return null;
        } else {
            if (op == 2) {
                return JOBS.remove(p.getUUID()) == null ? "Работы у вас нет." : null;
            }

            CityPlan.Parcel house = null;

            for (CityPlan.Parcel h : CityBuilder.PLAN.forSale()) {
                if (h.id() == arg) {
                    house = h;
                }
            }

            if (house == null) {
                return "Такого дома в продаже нет.";
            }

            Country co = Country.get(p.level().getServer());
            if (co.owners.containsKey(house.id())) {
                return co.owners.get(house.id()).equals(p.getUUID()) ? "Этот дом уже ваш." : "Дом уже продан.";
            }

            boolean river = house.kind() == 3;
            if (river) {
                String why = RailBorder.canWork(p);
                if (why != null) {
                    return "Дом у реки продают только с рабочей визой, ВНЖ или гражданством. " + why;
                }
            }

            int price = river ? c.riverHousePrice : c.housePrice;
            if (Eldaria.citizen(p.level().getServer(), p.getUUID())) {
                price = (int)Math.round(price * 0.9);
            }
            String why = Country.pay(p, price);
            if (why != null) {
                return why;
            }

            co.owners.put(house.id(), p.getUUID());
            co.ownerNames.put(house.id(), p.getGameProfile().name());
            co.powered.remove(house.id());
            co.setDirty();
            soldSign(p.level(), house, p.getGameProfile().name());
            Messenger.post(
                p.level().getServer(),
                3,
                CityPlan.title(house) + " в " + RailConfig.get().foreignCity + " продан: новый хозяин — " + p.getGameProfile().name() + " из Кредитограда."
            );
            say(
                p,
                "Поздравляем с покупкой! "
                    + CityPlan.title(house)
                    + " теперь ваш — ключи у вас, дверь откроется только вам. "
                    + where(house)
                    + " В телефоне: Навигатор → «Мой дом в "
                    + RailConfig.get().foreignCity
                    + "»; такси на площади довезёт: «Мой дом». Электричество подключат, как только окажетесь рядом с домом."
            );
            power(p.level().getServer(), false);
            return null;
        }
    }

    static CityPlan.Parcel ownHome(ServerPlayer p) {
        Country co = Country.get(p.level().getServer());

        for (CityPlan.Parcel h : CityBuilder.PLAN.parcels) {
            if (p.getUUID().equals(co.owners.get(h.id()))) {
                return h;
            }
        }

        return null;
    }

    static String where(CityPlan.Parcel h) {
        double[] d = door(h, false);
        int dist = (int)Math.round(Math.hypot(d[0], d[1] - 60.0));
        String side = d[0] < -6.0 ? " левее главной улицы" : (d[0] > 6.0 ? " правее главной улицы" : " на главной улице");
        return "Он в " + dist + " блоках от фонтана на привокзальной площади," + side + (h.kind() == 3 ? ", на набережной." : ".");
    }

    public static JsonArray homesJson(ServerPlayer p) {
        JsonArray arr = new JsonArray();
        CityLife.Frame f = frame();
        if (f == null) {
            return arr;
        }

        Country co = Country.get(p.level().getServer());

        for (CityPlan.Parcel h : CityBuilder.PLAN.parcels) {
            if (p.getUUID().equals(co.owners.get(h.id()))) {
                double[] d = door(h, false);
                Vec3 v = f.world(d[0], d[1], 0.0);
                JsonObject o = new JsonObject();
                o.addProperty("title", CityPlan.title(h));
                o.addProperty("x", (int)Math.floor(v.x));
                o.addProperty("z", (int)Math.floor(v.z));
                arr.add(o);
            }
        }

        return arr;
    }

    private static void soldSign(ServerLevel level, CityPlan.Parcel p, String owner) {
        CityLife.Frame f = frame();
        if (f != null) {
            double[] d = door(p, false);
            double da = p.front() >= 2 ? 2.0 : 0.0;
            double dw = p.front() >= 2 ? 0.0 : 2.0;
            BlockPos pos = BlockPos.containing(f.world(d[0] + da, d[1] + dw, 0.0));

            for (BlockPos q : new BlockPos[]{pos, pos.above(), pos.below()}) {
                if (level.getBlockEntity(q) instanceof SignBlockEntity sign) {
                    sign.setText(
                        new SignText()
                            .setMessage(0, Component.literal("ПРОДАНО"))
                            .setMessage(1, Component.literal(owner))
                            .setMessage(2, Component.literal(""))
                            .setMessage(3, Component.literal("")),
                        true
                    );
                    sign.setChanged();
                    level.sendBlockUpdated(q, level.getBlockState(q), level.getBlockState(q), 3);
                }
            }
        }
    }

    public static String taxi(ServerPlayer p, int dest) {
        if (nearRole(p, 4) == null) {
            return "Такси далеко.";
        }

        if (dest >= 0 && dest <= 5) {
            CityLife.Frame f = frame();
            if (f == null) {
                return "Город не готов.";
            }

            double[] home = null;
            if (dest == 5) {
                CityPlan.Parcel h = ownHome(p);
                if (h == null) {
                    return "У вас нет дома в городе — купить можно в ратуше на рыночной площади.";
                }

                home = door(h, false);
            }

            RailConfig c = RailConfig.get();
            String why = Country.pay(p, c.taxiFare);
            if (why != null) {
                return why;
            }

            Vec3 to = home != null ? f.world(home[0], home[1], 0.0) : f.world(TAXI_TO[dest][0], TAXI_TO[dest][1], 0.0);
            p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 30, 0, false, false));
            p.teleportTo(p.level(), to.x, to.y, to.z, Set.of(), p.getYRot(), p.getXRot(), false);
            say(p, "Такси довезло вас: " + TAXI_NAMES[dest] + ". С вас " + c.taxiFare + " " + c.currency + ".");
            return null;
        } else {
            return "Туда не возим.";
        }
    }

    private static String housesInfo(MinecraftServer server) {
        Country co = Country.get(server);
        RailConfig c = RailConfig.get();
        StringBuilder sb = new StringBuilder();

        for (CityPlan.Parcel h : CityBuilder.PLAN.forSale()) {
            boolean river = h.kind() == 3;
            sb.append(h.id())
                .append(':')
                .append(river ? 1 : (CityPlan.mansion(h) ? 2 : 0))
                .append(':')
                .append(river ? c.riverHousePrice : c.housePrice)
                .append(':')
                .append(co.ownerNames.getOrDefault(h.id(), ""))
                .append(':')
                .append(CityPlan.title(h))
                .append(';');
        }

        return sb.toString() + "|" + c.jobPay;
    }

    public static String debugDoor(ServerPlayer p, int parcelId) {
        CityPlan.Parcel h = null;

        for (CityPlan.Parcel q : CityBuilder.PLAN.parcels) {
            if (parcelId < 0 ? q.kind() == 0 && q.w0() > 0 : q.id() == parcelId) {
                h = q;
                break;
            }
        }

        CityLife.Frame f = frame();
        if (h != null && f != null) {
            double[] d = cell(h, 1);
            BlockPos pos = BlockPos.containing(f.world(d[0], d[1], 1.0));
            p.level().getChunk(pos);
            String block = p.level().getBlockState(pos).getBlock().getName().getString();
            InteractionResult r = onUseBlock(p, p.level(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
            return block + " → " + (r == InteractionResult.FAIL ? "заперта" : "открыта");
        } else {
            return "нет дома";
        }
    }

    /** Для автотеста: где дверь купленного игроком дома. */
    public static Vec3 debugHomeDoor(ServerPlayer p) {
        CityPlan.Parcel h = ownHome(p);
        CityLife.Frame f = frame();
        if (h == null || f == null) {
            return null;
        }

        double[] d = door(h, false);
        return f.world(d[0], d[1], 0.0);
    }

    public static int[] debugJob(ServerPlayer p) {
        return JOBS.get(p.getUUID());
    }

    public static InteractionResult onUseBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide()
            && level instanceof ServerLevel sl
            && sl == sl.getServer().overworld()
            && level.getBlockState(hit.getBlockPos()).getBlock() instanceof DoorBlock) {
            CityLife.Frame f = frame();
            if (f == null) {
                return InteractionResult.PASS;
            }

            BlockPos pos = hit.getBlockPos();
            double[] aw = f.local(pos.getX() + 0.5, pos.getZ() + 0.5);
            int a = (int)Math.floor(aw[0]);
            int w = (int)Math.floor(aw[1]);
            if (!CityBuilder.core(a, w)) {
                return InteractionResult.PASS;
            }

            CityPlan.Parcel p = CityBuilder.PLAN.at(a, w);
            if (p == null) {
                return InteractionResult.PASS;
            }

            Country co = Country.get(sl.getServer());
            UUID owner = co.owners.get(p.id());
            if (owner != null && owner.equals(player.getUUID())) {
                return InteractionResult.PASS;
            }

            if (player instanceof ServerPlayer sp) {
                boolean sale = p.kind() == 2 || p.kind() == 3;
                say(
                    sp,
                    owner != null
                        ? "Заперто: дом принадлежит " + co.ownerNames.getOrDefault(p.id(), "другому хозяину") + "."
                        : (sale ? "Дом продаётся — купить можно в ратуше на рыночной площади." : "Заперто: здесь живут люди.")
                );
            }

            return InteractionResult.FAIL;
        } else {
            return InteractionResult.PASS;
        }
    }

    public static final class CityGoods {
        public static final String[] STALL = new String[]{"Овощи и фрукты", "Пекарня «Брецель»", "Мясо и рыба", "Мёд и сувениры"};
        public static final Item[][] ITEMS = new Item[][]{
            {Items.APPLE, Items.CARROT, Items.POTATO, Items.MELON_SLICE, Items.SWEET_BERRIES},
            {Items.BREAD, Items.COOKIE, Items.PUMPKIN_PIE, Items.CAKE},
            {Items.COOKED_BEEF, Items.COOKED_PORKCHOP, Items.COOKED_SALMON, Items.COOKED_COD},
            {Items.HONEY_BOTTLE, Items.LANTERN, Items.PAINTING, Items.FLOWER_POT}
        };
        public static final String[][] NAMES = new String[][]{
            {"Яблоко", "Морковь", "Картофель", "Ломтик дыни", "Ягоды"},
            {"Хлеб", "Печенье", "Тыквенный пирог", "Торт"},
            {"Жаркое", "Свиная отбивная", "Жареный лосось", "Жареная треска"},
            {"Мёд", "Фонарь ручной работы", "Картина с видом города", "Цветочный горшок"}
        };
        private static final int[][] BASE = new int[][]{{1, 1, 1, 1, 1}, {2, 1, 4, 9}, {4, 4, 3, 3}, {3, 6, 10, 2}};
        public static double factor = 1.0;

        private CityGoods() {
        }

        public static int price(int stall, int item) {
            return Math.max(1, (int)Math.round(BASE[stall][item] * RailConfig.get().marketPriceFactor * factor));
        }
    }

    record Frame(double bx, double bz, double fx, double fz, int g) {
        Vec3 world(double a, double w, double dy) {
            return new Vec3(this.bx + this.fx * a - this.fz * w, this.g + dy, this.bz + this.fz * a + this.fx * w);
        }

        double[] local(double x, double z) {
            double dx = x - this.bx;
            double dz = z - this.bz;
            return new double[]{dx * this.fx + dz * this.fz, -dx * this.fz + dz * this.fx};
        }
    }
}

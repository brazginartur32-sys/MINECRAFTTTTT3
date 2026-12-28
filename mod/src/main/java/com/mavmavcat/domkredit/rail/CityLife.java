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
    /** Начальники мастерских и контор: 1020 + номер профессии, 1030 — Биржа труда. */
    static final int BOSS_SLOT = 1020;
    static final int LABOUR_SLOT = 1030;
    static final double[][] STALLS = new double[][]{{9.5, 161.5}, {-14.5, 161.5}, {17.5, 171.5}, {-14.5, 181.5}};
    public static final String[] TAXI_NAMES = new String[]{"Вокзал", "Рыночная площадь", "Ратуша", "Церковь", "Набережная", "Мой дом"};
    static final int TAXI_HOME = 5;
    private static final double[][] TAXI_TO = new double[][]{{12.5, 50.5}, {0.5, 158.5}, {0.5, 188.5}, {70.5, 188.5}, {20.5, 262.5}};
    static final String[] BOSS = new String[]{
        "Курт Штемпель (почта)", "Йохан Кофферман (багаж)", "Густав Мельник (пекарня)", "Ингрид Бланк (Штадтверке)",
        "Дядя Хеннинг (артель)", "Вольфганг Цигель (Штайнбау)", "Капитан Вахтель (стража)", "Фрау Актенбаум (канцелярия)"
    };
    private static final String LABOUR = "Лизель Арбайт (Биржа труда)";
    private static final Map<Integer, UUID> NPCS = new HashMap<>();
    private static final Map<Integer, double[]> POSTS = new HashMap<>();
    private static CityLife.Frame frame;
    private static RailRoute frameOf;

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

    public static boolean inCity(net.minecraft.world.level.Level level, BlockPos pos) {
        CityLife.Frame f = level.dimension() == net.minecraft.world.level.Level.OVERWORLD ? frame() : null;
        if (f == null) {
            return false;
        }

        double[] aw = f.local(pos.getX() + 0.5, pos.getZ() + 0.5);
        return CityBuilder.core((int)Math.floor(aw[0]), (int)Math.floor(aw[1]));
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

        CityKeeper.tick(server);

        if (server.getTickCount() % 10 != 0) {
            return;
        }

        CityLife.Frame f = frame();
        if (f == null) {
            return;
        }

        ServerLevel level = server.overworld();
        List<ServerPlayer> near = new ArrayList<>();
        for (ServerPlayer p : level.players()) {
            if (Math.abs(p.getX() - f.bx()) < 460.0 && Math.abs(p.getZ() - f.bz()) < 460.0 && p.isAlive()) {
                double[] aw = f.local(p.getX(), p.getZ());
                if (aw[0] > -220.0 && aw[0] < 220.0 && aw[1] > -190.0 && aw[1] < 400.0) {
                    near.add(p);
                }
            }
        }

        Vec3 st = f.world(0.0, 30.0, 1.0);
        boolean built = RailNet.get(server).done.contains(ChunkPos.asLong((int)Math.floor(st.x) >> 4, (int)Math.floor(st.z) >> 4));
        if (near.isEmpty() || !built) {
            clear(level);
            return;
        }

        CityFolk.tick(level, f, near);
        if (server.getTickCount() % 20 == 10) {
            CityService.tick(server);
        }

        if (server.getTickCount() % 20 == 0) {
            staff(server, level, f, near);
            Hotel.tick(server, level, f, near);
        }
    }

    /** Те, кто всегда на своём посту: обменник, торговцы, чиновник, таксист и начальники работ. */
    private static void staff(MinecraftServer server, ServerLevel level, CityLife.Frame f, List<ServerPlayer> near) {
        RailConfig c = RailConfig.get();
        ensure(level, f, near, EXCHANGE_SLOT, CityNpcEntity.EXCHANGE, 6, c.cityStaff[0]);
        for (int k = 0; k < STALLS.length; k++) {
            ensure(level, f, near, MARKET_SLOT + k, CityNpcEntity.MARKET, 7 + k % 2, c.cityStaff[1 + k]);
        }

        ensure(level, f, near, CLERK_SLOT, CityNpcEntity.CLERK, 9, c.cityStaff[5]);
        ensure(level, f, near, TAXI_SLOT, CityNpcEntity.TAXI, 10, c.cityStaff[6]);
        for (int j = 0; j < BOSS.length; j++) {
            ensure(level, f, near, BOSS_SLOT + j, CityNpcEntity.BOSS, (j * 5 + 2) % 11, BOSS[j]);
        }

        ensure(level, f, near, LABOUR_SLOT, CityNpcEntity.BOSS, 7, LABOUR);
        for (int k = 0; k < CityService.MENU.length; k++) {
            ensure(level, f, near, CityService.SLOT + k, CityNpcEntity.SERVICE, (k * 3 + 1) % 11, CityService.MENU[k].staff());
        }

        Country co = Country.get(server);
        double war = com.mavmavcat.domkredit.war.WarEconomy.prices(server, true);
        double city = com.mavmavcat.domkredit.war.WarEconomy.cityFactor(server);
        int up = (int)Math.round((war - 1.0) * 100.0);
        CityLife.CityGoods.factor = co.marketFactor * city;
        String rate = String.format(Locale.ROOT, "%.3f|%.3f|%.3f", co.rate, co.yesterday, c.exchangeSpread);
        String houses = housesInfo(server);

        for (Entry<Integer, UUID> e : NPCS.entrySet()) {
            if (level.getEntity(e.getValue()) instanceof CityNpcEntity npc) {
                switch (npc.role()) {
                    case CityNpcEntity.EXCHANGE -> npc.setInfo(rate);
                    case CityNpcEntity.MARKET -> npc.setInfo(e.getKey() - MARKET_SLOT + "|" + String.format(Locale.ROOT, "%.3f", co.rate) + "|" + c.cardCommission
                        + "|" + String.format(Locale.ROOT, "%.3f", co.marketFactor * city) + "|" + up);
                    case CityNpcEntity.CLERK -> npc.setInfo(houses);
                    case CityNpcEntity.TAXI -> npc.setInfo(com.mavmavcat.domkredit.war.WarEconomy.city(c.taxiFare, war) + "|" + String.format(Locale.ROOT, "%.3f", co.rate) + "|" + c.cardCommission + "|" + up);
                    case CityNpcEntity.SERVICE -> npc.setInfo(e.getKey() - CityService.SLOT + "|" + String.format(Locale.ROOT, "%.3f", co.rate) + "|" + c.cardCommission
                        + "|" + String.format(Locale.ROOT, "%.3f", city) + "|" + up);
                    case CityNpcEntity.BOSS -> npc.setInfo(e.getKey() == LABOUR_SLOT ? "-1" : String.valueOf(e.getKey() - BOSS_SLOT));
                    default -> {
                    }
                }
            }
        }
    }

    /**
     * Купленные дома в городе подключаются к электричеству, как дома Кредитограда: в доме есть генератор,
     * он заправлен углём, провода протянуты к свету и технике.
     * Делаем это, когда дом загружен (хозяин или кто-то рядом), один раз на дом.
     */
    static void power(MinecraftServer server, boolean force) {
        CityLife.Frame f = frame();
        if (f == null || !com.mavmavcat.domkredit.house.Furniture.present()) {
            return;
        }

        Country co = Country.get(server);
        ServerLevel level = server.overworld();
        for (CityPlan.Parcel p : CityBuilder.PLAN.parcels) {
            UUID owner = co.owners.get(p.id());
            boolean wired = co.powered.contains(p.id());
            boolean socketed = co.powered.contains(-1 - p.id());
            if (owner == null || wired && socketed && !CityRenovation.needs(co, p)) {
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

            if (!CityRenovation.tick(server, level, f, p, owner)) {
                continue;
            }

            wired = co.powered.contains(p.id());
            socketed = co.powered.contains(-1 - p.id());
            int sockets = socketed ? 0 : sockets(level, f, p);
            co.powered.add(-1 - p.id());
            co.setDirty();
            if (wired) {
                continue;
            }

            List<BlockPos> furniture = new ArrayList<>();
            boolean generator = false;
            for (int a = p.a0(); a <= p.a1(); a++) {
                for (int w = p.w0(); w <= p.w1(); w++) {
                    Vec3 v = f.world(a + 0.5, w + 0.5, 0.0);
                    for (int dy = 0; dy <= 24; dy++) {
                        BlockPos q = BlockPos.containing(v.x, f.g() + dy, v.z);
                        BlockState st = level.getBlockState(q);
                        if (com.mavmavcat.domkredit.house.Furniture.isFurniture(st)) {
                            furniture.add(q);
                            generator |= isGenerator(st);
                        }
                    }
                }
            }

            int links = generator ? com.mavmavcat.domkredit.house.Furniture.wire(level, furniture) : 0;
            co.powered.add(p.id());
            ServerPlayer op = server.getPlayerList().getPlayer(owner);
            if (op != null) {
                say(
                    op,
                    generator
                        ? CityPlan.title(p) + ": электричество подключено — генератор заправлен углём, к свету и технике протянуто проводов: " + links
                            + (sockets > 0 ? ". Розетки: " + sockets + " — для телефона, повербанка и роутера." : ".")
                        : CityPlan.title(p) + ": генератора в доме нет — поставьте свой и протяните провода гаечным ключом."
                );
            }
        }
    }

    /** Купленный в городе дом: участок, хозяин, коробка в мире, коммуналка. */
    public record CityHome(int id, UUID owner, String title, int area, net.minecraft.world.level.levelgen.structure.BoundingBox box, Country.Util util) {
    }

    /** Дома, купленные в городе: своя энергосеть (графики ДТЕК её не касаются) и своя коммуналка в талерах. */
    public static List<CityHome> cityHomes(MinecraftServer server) {
        List<CityHome> out = new ArrayList<>();
        CityLife.Frame f = frame();
        if (f == null) {
            return out;
        }

        Country co = Country.get(server);
        for (Map.Entry<Integer, UUID> e : co.owners.entrySet()) {
            CityPlan.Parcel p = CityBuilder.PLAN.byId(e.getKey());
            if (p != null) {
                out.add(
                    new CityHome(
                        p.id(),
                        e.getValue(),
                        CityPlan.title(p),
                        p.width() * p.depth(),
                        net.minecraft.world.level.levelgen.structure.BoundingBox.fromCorners(
                            BlockPos.containing(f.world(p.a0() + 0.5, p.w0() + 0.5, -4.0)), BlockPos.containing(f.world(p.a1() + 0.5, p.w1() + 0.5, 30.0))
                        ),
                        co.utils.computeIfAbsent(p.id(), k -> new Country.Util())
                    )
                );
            }
        }

        out.sort(java.util.Comparator.comparingInt(CityHome::id));
        return out;
    }

    public static List<net.minecraft.world.level.levelgen.structure.BoundingBox> homes(MinecraftServer server) {
        return cityHomes(server).stream().map(CityHome::box).toList();
    }

    /** Две розетки у пола в разных углах дома: ближе к мебели, не у двери и не у воды. */
    private static int sockets(ServerLevel level, CityLife.Frame f, CityPlan.Parcel p) {
        List<BlockPos> put = new ArrayList<>();
        int have = 0;
        for (int a = p.a0(); a <= p.a1(); a++) {
            for (int w = p.w0(); w <= p.w1(); w++) {
                Vec3 v = f.world(a + 0.5, w + 0.5, 0.0);
                for (int y = 0; y < 16; y++) {
                    have += level.getBlockState(BlockPos.containing(v.x, f.g() + y, v.z)).is(com.mavmavcat.domkredit.ModBlocks.SOCKET) ? 1 : 0;
                }
            }
        }

        if (have >= 2) {
            // в новых домах розетки уже на чертеже
            return have;
        }

        for (int n = 0; n < 2; n++) {
            BlockPos best = null;
            Direction face = null;
            double score = -1.0E9;
            for (int a = p.a0() + 1; a < p.a1(); a++) {
                for (int w = p.w0() + 1; w < p.w1(); w++) {
                    Vec3 v = f.world(a + 0.5, w + 0.5, 0.0);
                    for (int dy = 0; dy <= 8; dy++) {
                        BlockPos q = BlockPos.containing(v.x, f.g() + dy, v.z);
                        if (!level.getBlockState(q).isAir()
                            || !level.getBlockState(q.above()).isAir()
                            || !level.getBlockState(q.below()).isFaceSturdy(level, q.below(), Direction.UP)
                            || put.stream().anyMatch(o -> o.distSqr(q) < 25.0)) {
                            continue;
                        }

                        double s = around(level, q) - dy * 0.5;
                        if (s <= score) {
                            continue;
                        }

                        for (Direction d : Direction.Plane.HORIZONTAL) {
                            BlockPos wall = q.relative(d);
                            if (com.mavmavcat.domkredit.house.HouseSockets.wall(level, wall)
                                && level.getBlockState(wall).isFaceSturdy(level, wall, d.getOpposite())
                                && level.getBlockState(q.relative(d.getOpposite())).isAir()) {
                                best = q;
                                face = d.getOpposite();
                                score = s;
                                break;
                            }
                        }
                    }
                }
            }

            if (best == null) {
                break;
            }

            level.setBlock(
                best,
                com.mavmavcat.domkredit.ModBlocks.SOCKET.defaultBlockState().setValue(com.mavmavcat.domkredit.power.SocketBlock.FACING, face),
                3
            );
            put.add(best);
        }

        return put.size();
    }

    /** Насколько место подходит для розетки: в комнате (есть потолок), рядом мебель, но не дверь, не плита и не раковина. */
    private static double around(ServerLevel level, BlockPos q) {
        boolean roof = false;
        for (int dy = 2; dy <= 8 && !roof; dy++) {
            roof = !level.getBlockState(q.above(dy)).isAir();
        }

        if (!roof) {
            return -1.0E9;
        }

        double s = 0.0;
        for (BlockPos o : BlockPos.betweenClosed(q.offset(-2, 0, -2), q.offset(2, 1, 2))) {
            BlockState st = level.getBlockState(o);
            String path = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(st.getBlock()).getPath();
            boolean close = Math.abs(o.getX() - q.getX()) <= 1 && Math.abs(o.getZ() - q.getZ()) <= 1;
            if (close && (path.contains("door") || path.endsWith("_sink") || path.endsWith("_stove") || path.endsWith("_bath") || path.endsWith("_basin"))) {
                return -1.0E9;
            }

            if (com.mavmavcat.domkredit.house.Furniture.isFurniture(st)) {
                s++;
            }
        }

        return s;
    }

    private static boolean isGenerator(BlockState s) {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().endsWith("electricity_generator");
    }

    static boolean loaded(ServerLevel level, CityLife.Frame f, CityPlan.Parcel p) {
        for (int a : new int[]{p.a0(), p.a1()}) {
            for (int w : new int[]{p.w0(), p.w1()}) {
                Vec3 v = f.world(a + 0.5, w + 0.5, 0.0);
                BlockPos q = BlockPos.containing(v);
                // квартал ещё строится — рано решать, есть ли в доме генератор
                if (!level.hasChunkAt(q) || !RailNet.get(level.getServer()).done.contains(ChunkPos.asLong(q.getX() >> 4, q.getZ() >> 4))) {
                    return false;
                }
            }
        }

        return true;
    }

    private static void ensure(ServerLevel level, CityLife.Frame f, List<ServerPlayer> near, int slot, int role, int skin, String name) {
        double[] at = post(slot);
        if (at == null) {
            return;
        }

        Vec3 p = f.world(at[0], at[1], 0.0);
        double d = Double.MAX_VALUE;
        for (ServerPlayer pl : near) {
            d = Math.min(d, Math.hypot(pl.getX() - p.x, pl.getZ() - p.z));
        }

        UUID id = NPCS.get(slot);
        Entity e = id == null ? null : level.getEntity(id);
        if (e instanceof CityNpcEntity npc && npc.isAlive()) {
            if (d > 100.0) {
                npc.discard();
                NPCS.remove(slot);
            }

            return;
        }

        BlockPos bp = BlockPos.containing(p);
        if (d > 80.0 || !level.isPositionEntityTicking(bp) || level.getBlockState(bp.below()).isAir()) {
            return;
        }

        CityNpcEntity npc = ModEntities.CITY_NPC.create(level, EntitySpawnReason.EVENT);
        if (npc != null) {
            npc.slot = slot;
            npc.setup(role, skin, name);
            npc.setPos(p.x, p.y, p.z);
            face(npc, f, at);
            level.addFreshEntity(npc);
            NPCS.put(slot, npc.getUUID());
        }
    }

    private static void face(CityNpcEntity npc, CityLife.Frame f, double[] at) {
        Vec3 d = f.world(at[2], at[3], 0.0).subtract(f.world(0.0, 0.0, 0.0));
        float yaw = (float)Math.toDegrees(Math.atan2(-d.x, d.z));
        npc.setYRot(yaw);
        npc.setYBodyRot(yaw);
        npc.setYHeadRot(yaw);
    }

    private static void clear(ServerLevel level) {
        for (UUID id : NPCS.values()) {
            Entity e = level.getEntity(id);
            if (e != null) {
                e.discard();
            }
        }

        NPCS.clear();
        CityFolk.clear(level);
    }

    static void replanned() {
        POSTS.clear();
        CityFolk.replanned();
    }

    public static void reset() {
        CityKeeper.reset();
        NPCS.clear();
        POSTS.clear();
        CityService.reset();
        Hotel.reset();
        CityFolk.reset();
        frame = null;
        frameOf = null;
    }

    public static int population(MinecraftServer server) {
        int n = 0;

        for (UUID id : NPCS.values()) {
            if (server.overworld().getEntity(id) != null) {
                n++;
            }
        }

        return n + CityFolk.alive(server.overworld());
    }

    public static CityNpcEntity debugNpc(MinecraftServer server, int slot) {
        if (slot < EXCHANGE_SLOT) {
            return CityFolk.npc(server.overworld(), slot);
        }

        UUID id = NPCS.get(slot);
        return id != null && server.overworld().getEntity(id) instanceof CityNpcEntity n ? n : null;
    }

    static void idle(CityNpcEntity npc) {
        if (!(npc.level() instanceof ServerLevel level)) {
            return;
        }

        CityLife.Frame f = frame();
        if (f == null || npc.slot < 0) {
            npc.discard();
        } else if (npc.role() == CityNpcEntity.RESIDENT) {
            CityFolk.drive(npc, level, f);
        } else if (npc.tickCount % 40 == 0) {
            double[] at = post(npc.slot);
            if (at == null || !npc.getUUID().equals(NPCS.get(npc.slot))) {
                npc.discard();
                return;
            }

            Vec3 t = f.world(at[0], at[1], 0.0);
            if (npc.position().distanceTo(t) > 0.8) {
                npc.teleportTo(t.x, t.y, t.z);
            }

            if (level.getNearestPlayer(npc, 8.0) == null) {
                face(npc, f, at);
            }

            if (!npc.gesturing()) {
                CityManners.post(npc);
            }
        }
    }

    /** Для проверки: чем заняты те, кто рядом. */
    public static List<Integer> debugActs(ServerPlayer p, double far) {
        return CityManners.acts(p, far);
    }

    /** Пост: {a, w, куда смотреть по a, по w}; null — такого места в городе нет. */
    static double[] post(int slot) {
        double[] have = POSTS.get(slot);
        if (have != null || POSTS.containsKey(slot)) {
            return have;
        }

        double[] at;
        if (slot == EXCHANGE_SLOT) {
            at = new double[]{15.5, 11.5, 0.0, 1.0};
        } else if (slot >= MARKET_SLOT && slot < MARKET_SLOT + STALLS.length) {
            double[] s = STALLS[slot - MARKET_SLOT];
            at = new double[]{s[0], s[1], 0.0, -1.0};
        } else if (slot == TAXI_SLOT) {
            at = new double[]{12.5, 52.5, -1.0, 0.0};
        } else if (slot == BOSS_SLOT + Eldaria.PORTER) {
            at = new double[]{-17.5, 11.5, 0.0, 1.0};
        } else if (slot == CLERK_SLOT) {
            at = desk(CityPlan.Type.TOWNHALL, 0);
        } else if (slot == BOSS_SLOT + Eldaria.CLERK) {
            at = desk(CityPlan.Type.TOWNHALL, 1);
        } else if (slot >= CityService.SLOT) {
            CityPlan.Parcel p = CityService.byMenu(slot - CityService.SLOT);
            at = p == null ? null : desk(p, 0);
        } else if (slot == LABOUR_SLOT) {
            at = desk(CityPlan.Type.LABOUR, 0);
        } else {
            CityPlan.Type t = office(slot - BOSS_SLOT);
            at = t == null ? null : desk(t, 0);
        }

        POSTS.put(slot, at);
        return at;
    }

    /** Где начинается работа этой профессии (вокзал — не участок, поэтому null). */
    static CityPlan.Type office(int job) {
        return switch (job) {
            case Eldaria.POST -> CityPlan.Type.POST;
            case Eldaria.BAKERY -> CityPlan.Type.BAKERY;
            case Eldaria.CLEANER -> CityPlan.Type.DEPOT;
            case Eldaria.FISHER -> CityPlan.Type.ARTEL;
            case Eldaria.MASON -> CityPlan.Type.BUILDERS;
            case Eldaria.WATCH -> CityPlan.Type.GUARD;
            case Eldaria.CLERK -> CityPlan.Type.TOWNHALL;
            default -> null;
        };
    }

    private static double[] desk(CityPlan.Type type, int k) {
        return desk(CityBuilder.PLAN.byType(type), k);
    }

    private static double[] desk(CityPlan.Parcel p, int k) {
        if (p == null) {
            return null;
        }

        List<double[]> staff = CityArch.of(CityBuilder.PLAN, p).staff;
        if (k >= staff.size()) {
            return null;
        }

        double[] s = staff.get(k);
        int turn = (int)s[2];
        double[] at = p.aw(s[0], s[1]);
        double[] to = p.aw(s[0] + (turn == 2 ? -1 : (turn == 3 ? 1 : 0)), s[1] + (turn == 0 ? -1 : (turn == 1 ? 1 : 0)));
        return new double[]{at[0], at[1], to[0] - at[0], to[1] - at[1]};
    }

    static void talk(ServerPlayer p, CityNpcEntity npc) {
        String law = com.mavmavcat.domkredit.law.Abroad.folk(p);
        if (law != null) {
            npc.sayTo(p, law);
            return;
        }

        String war = com.mavmavcat.domkredit.war.WarService.phrase(p, npc.slot);
        if (war != null) {
            npc.sayTo(p, war);
            return;
        }

        long day = p.level().getDayTime();
        long hour = (day / 1000L + 6L) % 24L;
        String hello = hour < 5L || hour >= 22L ? "Доброй ночи" : (hour < 11L ? "Доброе утро" : (hour < 18L ? "Добрый день" : "Добрый вечер"));
        Country c = Country.get(p.level().getServer());
        RailConfig cfg = RailConfig.get();
        String rate = c.rate > c.yesterday + 0.005 ? "талер опять подорожал" : (c.rate < c.yesterday - 0.005 ? "талер чуть подешевел" : "курс стоит");
        npc.sayTo(p, hello + "! Я " + npc.name() + ". " + CityFolk.busy(npc.slot, p.level()) + " А " + rate + ": " + Country.fmt(c.rate) + " ₭ за " + cfg.currency + ".");
    }

    public static void opened(ServerPlayer p, CityNpcEntity npc) {
        if (npc.role() == CityNpcEntity.BOSS) {
            Eldaria.met(p, npc.slot - BOSS_SLOT);
        }

        com.mavmavcat.domkredit.war.Hours.Place at = switch (npc.role()) {
            case 1 -> com.mavmavcat.domkredit.war.Hours.Place.EXCHANGE;
            case 2 -> com.mavmavcat.domkredit.war.Hours.Place.SHOP;
            case 4 -> com.mavmavcat.domkredit.war.Hours.Place.TAXI;
            case CityNpcEntity.SERVICE -> CityService.shift(npc.slot - CityService.SLOT);
            default -> null;
        };
        String shut = at == null ? null : com.mavmavcat.domkredit.war.Hours.closed(p.level().getServer(), true, at);
        if (shut != null) {
            say(p, npc.name() + ": «" + shut + "»");
        }
    }

    private static void say(ServerPlayer p, String text) {
        ModChat.send(p, Country.tag("Штайнбург", text));
    }

    private static CityNpcEntity nearRole(ServerPlayer p, int role) {
        CityNpcEntity best = null;
        for (CityNpcEntity n : p.level().getEntitiesOfClass(CityNpcEntity.class, p.getBoundingBox().inflate(6.0))) {
            if (n.role() == role && (best == null || n.distanceToSqr(p) < best.distanceToSqr(p))) {
                best = n;
            }
        }

        return best;
    }

    public static String exchange(ServerPlayer p, int amount, boolean sell) {
        if (nearRole(p, 1) == null) {
            return "Обменник далеко.";
        }

        String shut = com.mavmavcat.domkredit.war.Hours.closed(p.level().getServer(), true, com.mavmavcat.domkredit.war.Hours.Place.EXCHANGE);
        if (shut != null) {
            return shut;
        }

        if (sell && amount <= 0) {
            amount = -1;
        }

        String why = sell ? Country.sellTalers(p, amount) : Country.buyTalers(p, amount);
        if (why == null) {
            com.mavmavcat.domkredit.law.Abroad.desk(p, 30);
        }

        return why;
    }

    public static String marketBuy(ServerPlayer p, int stall, int item) {
        CityNpcEntity n = nearRole(p, 2);
        if (n == null || n.slot - 1001 != stall) {
            return "Торговца рядом нет.";
        }

        String shut = com.mavmavcat.domkredit.war.Hours.closed(p.level().getServer(), true, com.mavmavcat.domkredit.war.Hours.Place.SHOP);
        if (shut != null) {
            return shut;
        }

        if (stall >= 0 && stall < CityLife.CityGoods.ITEMS.length && item >= 0 && item < CityLife.CityGoods.ITEMS[stall].length) {
            CityLife.CityGoods.factor = Country.get(p.level().getServer()).marketFactor * com.mavmavcat.domkredit.war.WarEconomy.cityFactor(p.level().getServer());
            int price = CityLife.CityGoods.price(stall, item);
            String why = Country.pay(p, price);
            if (why != null) {
                return why;
            }

            ItemStack stack = new ItemStack(CityLife.CityGoods.ITEMS[stall][item], CityLife.CityGoods.COUNT[stall][item]);
            Spoilage.stamp(stack, com.mavmavcat.domkredit.bank.BankService.now(p.level().getServer()));
            BankService.give(p, stack);
            say(p, n.name() + ": «" + CityLife.CityGoods.title(stall, item) + " — пожалуйста! Заходите ещё.»");
            return null;
        } else {
            return "Нет такого товара.";
        }
    }

    public static String service(ServerPlayer p, int item) {
        CityNpcEntity n = nearRole(p, CityNpcEntity.SERVICE);
        return n == null ? "За стойкой никого — подойдите ближе." : CityService.buy(p, n, item);
    }

    public static String clerk(ServerPlayer p, int op, int arg) {
        if (nearRole(p, 3) == null) {
            return "Чиновник далеко.";
        }

        if (op != 1) {
            return "Работа — на Бирже труда (Вокзальная улица, у площади) или у самих начальников: почта, пекарня, артель…";
        } else {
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

            if (!built(p.level().getServer(), house)) {
                return "Этот дом ещё достраивают — загляните чуть позже.";
            }

            boolean river = house.kind() == 3;
            if (river) {
                String why = RailBorder.canWork(p);
                if (why != null) {
                    return "Дом у реки продают только с рабочей визой, ВНЖ или гражданством. " + why;
                }
            }

            int price = price(house);
            if (Eldaria.citizen(p.level().getServer(), p.getUUID())) {
                price = (int)Math.round(price * 0.9);
            }
            String why = Country.pay(p, price);
            if (why != null) {
                return why;
            }

            co.owners.put(house.id(), p.getUUID());
            com.mavmavcat.domkredit.law.Abroad.desk(p, 80);
            co.ownerNames.put(house.id(), p.getGameProfile().name());
            co.powered.remove(house.id());
            co.renovated.add(house.id());
            co.setDirty();
            soldSign(p.level(), house, p.getGameProfile().name());
            Messenger.post(
                p.level().getServer(),
                3,
                CityPlan.title(house) + " в " + RailConfig.get().city("е") + " продан: новый хозяин — " + p.getGameProfile().name() + " из Кредитограда."
            );
            say(
                p,
                "Поздравляем с покупкой! "
                    + CityPlan.title(house)
                    + " теперь ваш — ключи у вас, дверь откроется только вам. "
                    + where(house)
                    + " В телефоне: Навигатор → «Мой дом в "
                    + RailConfig.get().city("е")
                    + "»; такси на площади довезёт: «Мой дом». Электричество подключат, как только окажетесь рядом с домом."
            );
            power(p.level().getServer(), false);
            return null;
        }
    }

    /** Цена дома: таунхаус дешевле особняка вдвое, вилла — на четверть, дом у реки — самый дорогой. */
    static int price(CityPlan.Parcel p) {
        RailConfig c = RailConfig.get();
        if (p.kind() == CityPlan.RIVER_HOUSE) {
            return c.riverHousePrice;
        }

        return switch (p.type()) {
            case TOWNHOUSE -> (int)Math.round(c.housePrice * 0.45);
            case VILLA -> (int)Math.round(c.housePrice * 0.75);
            default -> c.housePrice;
        };
    }

    /** Дом достроен целиком (все его чанки готовы): недостроенный продавать нельзя — купленное стройка больше не трогает. */
    private static boolean built(MinecraftServer server, CityPlan.Parcel p) {
        CityLife.Frame f = frame();
        if (f == null) {
            return false;
        }

        RailNet net = RailNet.get(server);
        for (int a = p.a0(); a <= p.a1(); a++) {
            for (int w = p.w0(); w <= p.w1(); w++) {
                Vec3 v = f.world(a + 0.5, w + 0.5, 0.0);
                if (!net.done.contains(ChunkPos.asLong((int)Math.floor(v.x) >> 4, (int)Math.floor(v.z) >> 4))) {
                    return false;
                }
            }
        }

        return true;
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

    /** Игрок у своего купленного дома в городе (с отступом). */
    public static boolean atHome(ServerPlayer p, int margin) {
        CityLife.Frame f = frame();
        CityPlan.Parcel h = f == null ? null : ownHome(p);
        if (h == null) {
            return false;
        }

        double[] aw = f.local(p.getX(), p.getZ());
        return aw[0] >= h.a0() - margin && aw[0] <= h.a1() + 1 + margin && aw[1] >= h.w0() - margin && aw[1] <= h.w1() + 1 + margin;
    }

    static String where(CityPlan.Parcel h) {
        double[] d = door(h, false);
        int dist = (int)Math.round(Math.hypot(d[0], d[1] - 60.0));
        String side = d[0] < -6.0 ? " левее главной улицы" : (d[0] > 6.0 ? " правее главной улицы" : " на главной улице");
        return "Адрес: " + CityBuilder.PLAN.address(h) + " — " + dist + " блоков от фонтана на привокзальной площади," + side + ".";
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

        String shut = com.mavmavcat.domkredit.war.Hours.closed(p.level().getServer(), true, com.mavmavcat.domkredit.war.Hours.Place.TAXI);
        if (shut != null) {
            return shut;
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
            int fare = com.mavmavcat.domkredit.war.WarEconomy.city(c.taxiFare, com.mavmavcat.domkredit.war.WarEconomy.prices(p.level().getServer(), true));
            String why = Country.pay(p, fare);
            if (why != null) {
                return why;
            }

            Vec3 to = home != null ? f.world(home[0], home[1], 0.0) : f.world(TAXI_TO[dest][0], TAXI_TO[dest][1], 0.0);
            p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 30, 0, false, false));
            p.teleportTo(p.level(), to.x, to.y, to.z, Set.of(), p.getYRot(), p.getXRot(), false);
            say(p, "Такси довезло вас: " + TAXI_NAMES[dest] + ". С вас " + fare + " " + c.currency + ".");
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
                .append(price(h))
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
            double[] d = cell(h, CityArch.doorZ(CityArch.of(CityBuilder.PLAN, h).b, h.width() / 2));
            BlockPos pos = BlockPos.containing(f.world(d[0], d[1], 1.0));
            p.level().getChunk(pos);
            String block = p.level().getBlockState(pos).getBlock().getName().getString();
            InteractionResult r = onUseBlock(p, p.level(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
            return block + " → " + (r == InteractionResult.FAIL ? "заперта" : "открыта");
        } else {
            return "нет дома";
        }
    }

    /** Для автотеста: точка в d шагах перед тем, кто стоит на посту slot. */
    public static Vec3 debugPost(int slot, double d) {
        CityLife.Frame f = frame();
        double[] at = post(slot);
        return f == null || at == null ? null : f.world(at[0] + at[2] * d, at[1] + at[3] * d, 0.0);
    }

    /** Для автотеста: среднее время тика сервера, мс. */
    public static double debugTickMs(MinecraftServer server) {
        return server.getAverageTickTimeNanos() / 1.0E6;
    }

    /** Для автотеста: жители рядом с игроками (см. CityFolk.trace). */
    public static List<double[]> debugFolk(MinecraftServer server) {
        CityLife.Frame f = frame();
        return f == null ? List.of() : CityFolk.trace(server.overworld(), f);
    }

    /** Для автотеста: где дверь купленного игроком дома. */
    /** Проверка: в трёх шагах за дверью своего дома. */
    public static Vec3 debugHomeInside(ServerPlayer p) {
        CityPlan.Parcel h = ownHome(p);
        CityLife.Frame f = frame();
        if (h == null || f == null) {
            return null;
        }

        double[] d = door(h, true);
        return f.world(d[0], d[1], 0.0);
    }

    public static Vec3 debugHomeDoor(ServerPlayer p) {
        CityPlan.Parcel h = ownHome(p);
        CityLife.Frame f = frame();
        if (h == null || f == null) {
            return null;
        }

        double[] d = door(h, false);
        return f.world(d[0], d[1], 0.0);
    }

    public static InteractionResult onUseBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide() && player instanceof ServerPlayer sp && level.getBlockState(hit.getBlockPos()).getBlock() instanceof net.minecraft.world.level.block.BedBlock) {
            String why = Hotel.bed(sp, hit.getBlockPos());
            if (why != null) {
                sp.displayClientMessage(Hotel.note(why), true);
                return InteractionResult.FAIL;
            }
        }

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
            if (p != null && p.type() == CityPlan.Type.HOTEL && player instanceof ServerPlayer sp) {
                String why = Hotel.door(sp, f, pos);
                if (why != null) {
                    Hotel.knock(level, pos);
                    sp.displayClientMessage(Hotel.note(why), true);
                    return InteractionResult.FAIL;
                }
            }

            if (p == null || p.kind() == CityPlan.SHOP || p.kind() == CityPlan.CIVIC || p.kind() == CityPlan.GREEN) {
                // магазины и конторы открыты для всех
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
        /** Сколько штук в одной покупке. */
        public static final int[][] COUNT = new int[][]{{4, 4, 4, 6, 6}, {2, 6, 1, 1}, {2, 2, 2, 2}, {1, 2, 1, 2}};
        public static double factor = 1.0;

        private CityGoods() {
        }

        public static String title(int stall, int item) {
            return NAMES[stall][item] + (COUNT[stall][item] > 1 ? " ×" + COUNT[stall][item] : "");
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

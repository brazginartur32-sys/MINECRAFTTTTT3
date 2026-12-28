package com.mavmavcat.domkredit.rail;

import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.entity.Guide;
import com.mavmavcat.domkredit.war.WarService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Гостиница «Адлер»: девять номеров на трёх этажах. Гость платит портье и получает свой номер до полудня следующего дня:
 * дверь открывается только ему, спать можно только в своей кровати. Остальные кровати города — чьи-то, в них не лечь.
 */
public final class Hotel {
    /** Номеров на этаже и этажей с номерами (первый этаж — стойка портье). */
    static final int ROW = 3;
    static final int ROOMS = 9;
    private static final int FH = 4;
    /** Отметка в {@link Country#renovated}: стены номеров в уже построенном городе достроены. */
    private static final int FIXED = -28;
    /** Кому показать дорогу к номеру и до какого такта. */
    private static final Map<UUID, Long> GUIDES = new HashMap<>();

    /** Номер гостя: какой и до какого времени (часы мира). */
    public record Stay(int room, long until) {
    }

    private Hotel() {
    }

    static void reset() {
        GUIDES.clear();
    }

    /** 0 → 201, 5 → 303, 8 → 403. */
    static int number(int room) {
        return (room / ROW + 2) * 100 + room % ROW + 1;
    }

    private static String floor(int room) {
        return switch (room / ROW) {
            case 0 -> "второй этаж";
            case 1 -> "третий этаж";
            default -> "четвёртый этаж";
        };
    }

    private static int bedX(int room) {
        return 1 + room % ROW * 5;
    }

    /** Действующий номер гостя (или null). */
    static Stay stay(MinecraftServer server, UUID who) {
        Stay s = Country.get(server).rooms.get(who);
        return s != null && s.until > BankService.now(server) ? s : null;
    }

    /** Свободный номер (−1 — мест нет). */
    private static int free(MinecraftServer server) {
        Country c = Country.get(server);
        long now = BankService.now(server);
        if (c.rooms.values().removeIf(s -> s.until <= now)) {
            c.setDirty();
        }

        for (int i = 0; i < ROOMS; i++) {
            int room = i;
            if (c.rooms.values().stream().noneMatch(s -> s.room == room)) {
                return i;
            }
        }

        return -1;
    }

    static String full(ServerPlayer p) {
        MinecraftServer server = p.level().getServer();
        return stay(server, p.getUUID()) == null && free(server) < 0 ? "Портье Генрих: «Мест нет, всё занято. Загляните завтра после полудня»." : null;
    }

    /** Гость заплатил: даём номер или продлеваем свой. Возвращает слова портье. */
    static String checkIn(ServerPlayer p) {
        MinecraftServer server = p.level().getServer();
        Country c = Country.get(server);
        long now = BankService.now(server);
        Stay old = stay(server, p.getUUID());
        Stay s = old != null ? new Stay(old.room, old.until + 24000L) : new Stay(free(server), (now / 24000L + 1L) * 24000L + 6000L);
        c.rooms.put(p.getUUID(), s);
        c.setDirty();
        GUIDES.put(p.getUUID(), server.overworld().getGameTime() + 2400L);
        com.mavmavcat.domkredit.law.Abroad.desk(p, 70);
        return old != null
            ? "«Номер " + number(s.room) + " остаётся за вами ещё на сутки»."
            : "«Ваш номер — " + number(s.room) + ", " + floor(s.room) + ". Ключ до полудня следующего дня: дверь откроется только вам, кровать застелена. Доброй ночи!»";
    }

    // ------------------------------------------------------------------ где что

    private static CityPlan.Parcel parcel() {
        return CityBuilder.PLAN.byType(CityPlan.Type.HOTEL);
    }

    /** {x, y, z} чертежа для точки мира или null, если это не гостиница. */
    private static int[] cell(CityLife.Frame f, BlockPos pos) {
        CityPlan.Parcel p = parcel();
        double[] aw = f.local(pos.getX() + 0.5, pos.getZ() + 0.5);
        int a = (int)Math.floor(aw[0]);
        int w = (int)Math.floor(aw[1]);
        return p == null || !p.contains(a, w) ? null : new int[]{p.u(a, w), pos.getY() - f.g() + 1, p.t(a, w)};
    }

    private static BlockPos world(CityLife.Frame f, int x, int y, int z) {
        double[] aw = parcel().aw(x, z);
        return BlockPos.containing(f.world(aw[0], aw[1], y - 0.5));
    }

    /** Номер, в котором (или в двери которого) эта клетка; −1 — коридор, лестница, первый этаж. */
    private static int room(int[] c) {
        if (c == null || c[1] <= FH || c[1] >= 4 * FH + 1 || c[2] < 3 || c[2] > 7) {
            return -1;
        }

        int col = (c[0] - 1) / 5;
        return c[0] < 1 || col >= ROW || (c[0] - 1) % 5 > 3 ? -1 : ((c[1] - 1) / FH - 1) * ROW + col;
    }

    // ------------------------------------------------------------------ двери и кровати

    /** Дверь в гостинице: null — пусть открывает, иначе — что сказать. */
    static String door(ServerPlayer p, CityLife.Frame f, BlockPos pos) {
        int room = room(cell(f, pos));
        if (room < 0) {
            return null;
        }

        Stay s = stay(p.level().getServer(), p.getUUID());
        if (s != null && s.room == room || room(cell(f, p.blockPosition())) == room) {
            // изнутри выпускают всегда
            return null;
        }

        return s == null ? "Номер " + number(room) + " заперт. Ключ — у портье Генриха на первом этаже: ночь стоит " + price(p.level().getServer()) + " " + com.mavmavcat.domkredit.bank.Wallet.TSIGN + "."
            : "Это номер " + number(room) + ", а ваш — " + number(s.room) + " (" + floor(s.room) + ").";
    }

    private static int price(MinecraftServer server) {
        for (CityService.Offer o : CityService.MENU[7].offers()) {
            if (o.kind() == CityService.ROOM) {
                return CityService.cost(server, o);
            }
        }

        return 10;
    }

    /** Можно ли лечь в эту кровать: null — можно. В городе спят только в своём доме и в оплаченном номере. */
    public static String bed(ServerPlayer p, BlockPos pos) {
        ServerLevel level = p.level();
        CityLife.Frame f = level == level.getServer().overworld() ? CityLife.frame() : null;
        if (f == null) {
            return null;
        }

        double[] aw = f.local(pos.getX() + 0.5, pos.getZ() + 0.5);
        int a = (int)Math.floor(aw[0]);
        int w = (int)Math.floor(aw[1]);
        CityPlan.Parcel q = CityBuilder.core(a, w) ? CityBuilder.PLAN.at(a, w) : null;
        if (q == null) {
            return null;
        }

        Country c = Country.get(level.getServer());
        UUID owner = c.owners.get(q.id());
        if (owner != null) {
            return owner.equals(p.getUUID()) ? null : "Это чужой дом: здесь живёт " + c.ownerNames.getOrDefault(q.id(), "другой хозяин") + ".";
        }

        if (q.type() == CityPlan.Type.HOTEL) {
            int room = room(cell(f, pos));
            Stay s = stay(level.getServer(), p.getUUID());
            if (s != null && s.room == room) {
                return null;
            }

            return s != null ? "Это чужая кровать. Ваш номер — " + number(s.room) + " (" + floor(s.room) + ")."
                : "Сначала заселитесь: портье Генрих — за стойкой на первом этаже, ночь стоит " + price(p.level().getServer()) + " " + com.mavmavcat.domkredit.bank.Wallet.TSIGN + ".";
        }

        return switch (q.type()) {
            case CLINIC -> "Койки — для больных. Переночевать можно в гостинице «Адлер».";
            case GUARD -> "Это камера стражи. Сюда лучше не напрашиваться.";
            default -> q.kind() == CityPlan.SALE || q.kind() == CityPlan.RIVER_HOUSE ? "Дом ещё не ваш: купите его в ратуше — или снимите номер в гостинице «Адлер»."
                : "Здесь живут люди. Переночевать можно в гостинице «Адлер».";
        };
    }

    /** Проснулись в своём номере утром: отдохнули как следует. */
    public static void woke(ServerPlayer p, BlockPos bed) {
        ServerLevel level = p.level();
        CityLife.Frame f = level == level.getServer().overworld() ? CityLife.frame() : null;
        if (f == null || bed == null || Math.floorMod(level.getDayTime(), 24000L) > 1500L) {
            return;
        }

        Stay s = Country.get(level.getServer()).rooms.get(p.getUUID());
        if (s != null && s.room == room(cell(f, bed))) {
            p.setHealth(p.getMaxHealth());
            p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 400, 0, false, false, true));
            com.mavmavcat.domkredit.ModChat.send(p, Country.tag("Портье Генрих", "«Доброе утро! Завтрак — внизу». Вы отлично выспались."));
        }
    }

    // ------------------------------------------------------------------ такт

    /** Раз в секунду: проводить до номера, закрыть двери, выселить по времени, достроить стены. */
    static void tick(MinecraftServer server, ServerLevel level, CityLife.Frame f, List<ServerPlayer> near) {
        CityPlan.Parcel p = parcel();
        if (p == null) {
            return;
        }

        Vec3 mid = f.world((p.a0() + p.a1() + 1) / 2.0, (p.w0() + p.w1() + 1) / 2.0, 0.0);
        boolean close = near.stream().anyMatch(q -> q.distanceToSqr(mid) < 64.0 * 64.0);
        Country c = Country.get(server);
        long now = BankService.now(server);
        c.rooms.entrySet().removeIf(e -> {
            // часы мира перевели назад — номер не вечный
            if (e.getValue().until > now && e.getValue().until < now + 24000L * 40L) {
                return false;
            }

            ServerPlayer g = server.getPlayerList().getPlayer(e.getKey());
            if (g == null) {
                return false;
            }

            com.mavmavcat.domkredit.ModChat.send(g, Country.tag("Портье Генрих", "«Полдень, пора освобождать номер " + number(e.getValue().room) + ". Захотите остаться — я за стойкой»."));
            c.setDirty();
            return true;
        });
        GUIDES.entrySet().removeIf(e -> {
            ServerPlayer g = server.getPlayerList().getPlayer(e.getKey());
            Stay s = g == null ? null : stay(server, g.getUUID());
            if (s == null || g.level() != level || level.getGameTime() > e.getValue() || room(cell(f, g.blockPosition())) == s.room) {
                return true;
            }

            int y = (s.room / ROW + 1) * FH + 1;
            BlockPos at = world(f, bedX(s.room) + 1, y, 8);
            int up = at.getY() - g.blockPosition().getY();
            Guide.point(g, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, "Номер " + number(s.room) + (up > 2 ? " — вверх по лестнице" : ""));
            return false;
        });
        if (!close || !CityLife.loaded(level, f, p)) {
            return;
        }

        walls(server, level, f, p);
        for (int room = 0; room < ROOMS; room++) {
            BlockPos at = world(f, bedX(room) + 1, (room / ROW + 1) * FH + 1, 7);
            BlockState s = level.getBlockState(at);
            if (s.getBlock() instanceof DoorBlock d && s.getValue(DoorBlock.OPEN) && near.stream().noneMatch(q -> q.distanceToSqr(at.getX() + 0.5, at.getY(), at.getZ() + 0.5) < 9.0)) {
                d.setOpen(null, level, s, at, false);
            }
        }
    }

    /** До 1.28 у номеров возле лестницы не было стены: в уже построенном городе достраиваем, как только там никого и ничего не чинят. */
    private static void walls(MinecraftServer server, ServerLevel level, CityLife.Frame f, CityPlan.Parcel p) {
        Country co = Country.get(server);
        if (co.renovated.contains(FIXED)) {
            return;
        }

        BlockPos u = BlockPos.containing(f.world(p.a0() + 0.5, p.w0() + 0.5, 0.0));
        BlockPos v = BlockPos.containing(f.world(p.a1() + 0.5, p.w1() + 0.5, 0.0));
        if (WarService.scarred(level, Math.min(u.getX(), v.getX()), Math.min(u.getZ(), v.getZ()), Math.max(u.getX(), v.getX()), Math.max(u.getZ(), v.getZ()))) {
            return;
        }

        List<BlockPos> put = new ArrayList<>();
        for (int k = 1; k < 4; k++) {
            for (int z = 3; z <= 7; z++) {
                for (int y = 1; y <= 3; y++) {
                    put.add(world(f, 15, k * FH + y, z));
                }
            }
        }

        for (ServerPlayer q : level.players()) {
            for (BlockPos at : put) {
                if (q.getBoundingBox().inflate(0.4).intersects(new net.minecraft.world.phys.AABB(at))) {
                    return;
                }
            }
        }

        Direction along = RailStations.cardinal(f.fx(), f.fz());
        Direction right = RailStations.cardinal(-f.fz(), f.fx());
        List<Runnable> later = new ArrayList<>();
        for (int[] c : new int[][]{{15, 3}, {15, 4}, {15, 5}, {15, 6}, {15, 7}, {3, 8}, {8, 8}, {13, 8}}) {
            double[] aw = p.aw(c[0], c[1]);
            BlockPos base = world(f, c[0], 0, c[1]);
            BlockState[] col = CityBuilder.house(level, base.getX(), base.getZ(), (int)Math.floor(aw[0]), (int)Math.floor(aw[1]), f.g(), p, along, right, later);
            for (int k = 1; k < 4 && c[0] == 15; k++) {
                for (int y = k * FH + 1; y <= k * FH + 3; y++) {
                    BlockPos at = base.above(y);
                    BlockState cur = level.getBlockState(at);
                    if (cur != col[y] && !CityBuilder.keeps(level, at, cur)) {
                        level.setBlock(at, col[y], 18 | Block.UPDATE_SKIP_ON_PLACE);
                    }
                }
            }
        }

        later.forEach(Runnable::run);
        co.renovated.add(FIXED);
        co.setDirty();
    }

    /** Стук в запертую дверь. */
    static void knock(Level level, BlockPos pos) {
        level.playSound(null, pos, SoundEvents.CHEST_LOCKED, SoundSource.BLOCKS, 0.7F, 1.1F);
    }

    static Component note(String text) {
        return Component.literal(text).withStyle(ChatFormatting.YELLOW);
    }

    /** Автотест: клетки кровати и двери номера {кровать, дверь}. */
    public static BlockPos[] debugRoom(int room) {
        CityLife.Frame f = CityLife.frame();
        int y = (room / ROW + 1) * FH + 1;
        return f == null || parcel() == null ? null : new BlockPos[]{world(f, bedX(room), y, 4), world(f, bedX(room) + 1, y, 7), world(f, bedX(room) + 1, y, 9)};
    }

    public static int debugStay(MinecraftServer server, UUID who) {
        Stay s = stay(server, who);
        return s == null ? -1 : s.room;
    }

    public static String debugPay(ServerPlayer p) {
        String why = full(p);
        return why != null ? why : checkIn(p);
    }
}

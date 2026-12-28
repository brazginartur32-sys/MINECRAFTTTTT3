package com.mavmavcat.domkredit.test;

import com.mavmavcat.domkredit.ModItems;
import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.bank.Wallet;
import com.mavmavcat.domkredit.diia.Fines;
import com.mavmavcat.domkredit.food.FoodService;
import com.mavmavcat.domkredit.road.AccessRoads;
import com.mavmavcat.domkredit.road.RoadNet;
import com.mavmavcat.domkredit.road.RoadPlaces;
import com.mavmavcat.domkredit.road.RoadService;
import com.mavmavcat.domkredit.war.Hours;
import com.mavmavcat.domkredit.war.WarData;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Дом игрока: подъезд в обход кемпингов, штрафы с жалобой, режим работы и комендантский час (включается -Ddkm.homeTest). */
public class HomeClientGameTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("DKM-HOME");
    private int failures;
    private boolean relay;
    private TestSingleplayerContext sp;
    private ClientGameTestContext ctx;

    private void check(String what, boolean ok) {
        if (ok) {
            LOG.info("DKM-HOME OK: {}", what);
        } else {
            this.failures++;
            LOG.error("DKM-HOME FAIL: {}", what);
        }
    }

    private <T> T on(Function<ServerPlayer, T> f) {
        return this.sp.getServer().computeOnServer((MinecraftServer s) -> f.apply(s.getPlayerList().getPlayers().get(0)));
    }

    private void cmd(String s) {
        this.sp.getServer().runCommand(s);
    }

    private void look(double x, double y, double z, double tx, double ty, double tz) {
        double dx = tx - x;
        double dy = ty - y - 1.6;
        double dz = tz - z;
        this.cmd(String.format(Locale.ROOT, "tp @p %.2f %.2f %.2f %.1f %.1f", x, y, z, Math.toDegrees(Math.atan2(-dx, dz)), Math.toDegrees(-Math.atan2(dy, Math.hypot(dx, dz)))));
    }

    @Override
    public void runTest(ClientGameTestContext ctx) {
        String mode = System.getProperty("dkm.homeTest");
        if (mode == null) {
            return;
        }

        this.ctx = ctx;
        String seed = System.getProperty("dkm.seed", "777");
        ctx.runOnClient(mc -> {
            mc.options.renderDistance().set(6);
            mc.options.simulationDistance().set(6);
        });
        // рисовать каждый кадр в полный размер — самое медленное место теста: крупно только на снимках
        ctx.getInput().resizeWindow(256, 144);
        try (TestSingleplayerContext world = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(seed)).create()) {
            this.sp = world;
            ctx.waitTicks(60);
            this.cmd("gamemode spectator @p");
            this.cmd("gamerule advance_time false");
            this.cmd("gamerule spawn_mobs false");
            this.cmd("time set 3000");
            boolean ready = false;
            for (int i = 0; i < 160 && !ready; i++) {
                ctx.waitTicks(40);
                ready = this.on(p -> RoadService.ready(p.level().getServer()) != null);
            }

            this.check("дороги готовы", ready);
            this.on(p -> {
                Wallet.earn(p, 9000, "проверка");
                BankService.give(p, new ItemStack(ModItems.PHONE));
                return 0;
            });
            this.relay = mode.equals("relay");
            if (!mode.equals("roads") && !this.relay) {
                this.fines();
                this.hours();
            }

            this.roads();
        }

        LOG.info("DKM-HOME: ОШИБОК: {}", this.failures);
    }

    private void page(String page, String shot) {
        this.on(p -> {
            BankService.sync(p, true, null, page);
            return 0;
        });
        this.ctx.waitTicks(page.equals("FOOD") ? 160 : 16);
        if (page.equals("DIIA")) {
            this.ctx.runOnClient(mc -> {
                try {
                    var f = com.mavmavcat.domkredit.client.PhoneScreen.class.getDeclaredField("diiaTab");
                    f.setAccessible(true);
                    f.setInt(mc.screen, 2);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            });
            this.ctx.waitTicks(3);
        }

        this.ctx.takeScreenshot(TestScreenshotOptions.of(shot).withSize(854, 480));
        this.ctx.runOnClient(mc -> mc.setScreen(null));
        this.ctx.waitTicks(4);
    }

    // ------------------------------------------------------------------ штрафы

    private void fines() {
        int[] ids = this.on(p -> {
            // штраф за дом, которого нет: таким он и пришёл игроку
            BankData.Fine a = Fines.give(p.level().getServer(), p.getUUID(), 64, Fines.HOME, "Проживання в незареєстрованому будинку.", p.blockPosition(), 987654);
            BankData.Fine b = Fines.give(p, 32, Fines.POLICE, "Порушення комендантської години.");
            return new int[]{a.id, b.id};
        });
        this.check("долг 96 ₭", this.on(p -> BankData.get(p.level().getServer()).fines(p.getUUID())) == 96);
        String r = this.on(p -> Fines.appeal(p, ids[0]));
        String q = this.on(p -> Fines.appeal(p, ids[1]));
        this.page("DIIA", "home_fines_wait");
        this.cmd("time add 8000");
        this.ctx.waitTicks(80);
        int left = this.on(p -> BankData.get(p.level().getServer()).fines(p.getUUID()));
        this.check("штраф ни за что отменён, полицейский остался: " + left + " | " + r + " | " + q, left == 32);
        this.page("DIIA", "home_fines_done");
        // старый мир: долг без объяснений
        this.on(p -> {
            BankData d = BankData.get(p.level().getServer());
            d.fines.merge(p.getUUID(), 64, Integer::sum);
            Fines.onJoin(p);
            return 0;
        });
        left = this.on(p -> BankData.get(p.level().getServer()).fines(p.getUUID()));
        this.check("необъяснимый долг старого мира списан: " + left, left == 32);
        this.cmd("time set 27000");
    }

    // ------------------------------------------------------------------ режим работы

    private String shut(boolean foreign, Hours.Place place) {
        return this.on(p -> Hours.closed(p.level().getServer(), foreign, place));
    }

    private void hours() {
        this.check("мир: ночью всё открыто", this.shut(true, Hours.Place.CAFE) == null && this.shut(false, Hours.Place.FOOD) == null);
        this.on(p -> {
            WarData.get(p.level().getServer()).phase = WarData.WAR;
            return 0;
        });
        this.cmd("time set 27000");
        this.ctx.waitTicks(60);
        // 9:00 — открыто всё, если нет тревоги
        this.check("война, 9:00: кафе и доставка открыты: " + this.shut(true, Hours.Place.CAFE) + " / " + this.shut(false, Hours.Place.FOOD),
            this.shut(true, Hours.Place.CAFE) == null && this.shut(false, Hours.Place.FOOD) == null);
        this.page("WAR", "home_war_day");
        this.cmd("time set 41000");
        this.ctx.waitTicks(60);
        for (Hours.Place q : new Hours.Place[]{Hours.Place.CAFE, Hours.Place.SHOP, Hours.Place.FUN, Hours.Place.EXCHANGE, Hours.Place.TAXI}) {
            this.check("война, 23:00, Штайнбург, " + q.title + ": " + this.shut(true, q), this.shut(true, q) != null);
        }

        for (Hours.Place q : new Hours.Place[]{Hours.Place.FOOD, Hours.Place.TAXI, Hours.Place.LOADERS}) {
            this.check("война, 23:00, Кредитоград, " + q.title + ": " + this.shut(false, q), this.shut(false, q) != null);
        }

        this.check("больница и гостиница ночью работают", this.shut(true, Hours.Place.CLINIC) == null && this.shut(true, Hours.Place.HOTEL) == null);
        String food = this.on(p -> FoodService.place(p, "1", true));
        this.check("заказ еды ночью: " + food, food.startsWith("Закрыто"));
        this.page("FOOD", "home_food_night");
        this.page("WAR", "home_war_night");
        // комендантский час: улица у площади
        int[] hub = this.on(p -> {
            RoadNet n = RoadNet.get(p.level().getServer());
            return new int[]{n.hubX, n.hubZ};
        });
        this.cmd("tp @p " + hub[0] + " 120 " + hub[1]);
        this.ctx.waitTicks(100);
        int top = this.on(p -> {
            for (int dx = 9; dx < 40; dx++) {
                int h = p.level().getHeight(Types.MOTION_BLOCKING_NO_LEAVES, hub[0] + dx, hub[1] + 9);
                if (p.level().canSeeSky(new BlockPos(hub[0] + dx, h + 1, hub[1] + 9))) {
                    return h * 1000 + dx;
                }
            }

            return -1;
        });
        this.cmd("gamemode survival @p");
        this.cmd("tp @p " + (hub[0] + top % 1000) + ".5 " + top / 1000 + " " + (hub[1] + 9) + ".5");
        this.ctx.waitTicks(100);
        this.ctx.takeScreenshot(TestScreenshotOptions.of("home_curfew").withSize(854, 480));
        LOG.info("DKM-HOME улица: " + this.<String>on(p -> p.blockPosition().toShortString() + " небо " + p.level().canSeeSky(p.blockPosition().above()) + " площадь " + hub[0] + " " + hub[1] + " час " + Hours.curfew(p.level().getServer(), false)));
        for (int k = 0; k < 2; k++) {
            int was = this.on(p -> BankData.get(p.level().getServer()).fines(p.getUUID()));
            int n = this.on(p -> WarData.get(p.level().getServer()).curfew.getOrDefault(p.getUUID(), 0));
            for (int i = 0; i < 40 && this.on(p -> WarData.get(p.level().getServer()).curfew.getOrDefault(p.getUUID(), 0)) == n; i++) {
                this.ctx.waitTicks(40);
            }

            int now = this.on(p -> BankData.get(p.level().getServer()).fines(p.getUUID()));
            this.check((k == 0 ? "первый раз — предупреждение: " : "второй раз — штраф: ") + was + " → " + now, k == 0 ? now == was : now == was + Hours.FINE);
            this.on(p -> {
                Hours.reset();
                return 0;
            });
        }

        this.on(p -> {
            Hours.grant(p, 5);
            return 0;
        });
        this.check("пропуск выдан", this.on(Hours::pass));
        this.on(p -> {
            WarData.get(p.level().getServer()).phase = WarData.PEACE;
            return 0;
        });
        this.cmd("gamemode spectator @p");
        this.cmd("time set 51000");
    }

    // ------------------------------------------------------------------ дорога к дому

    private BlockState[] snap(int[] b, int y) {
        return this.on(p -> {
            List<BlockState> out = new ArrayList<>();
            for (int x = b[0]; x <= b[2]; x++) {
                for (int z = b[1]; z <= b[3]; z++) {
                    for (int k = -3; k <= 9; k++) {
                        out.add(p.level().getBlockState(new BlockPos(x, y + k, z)));
                    }
                }
            }

            return out.toArray(new BlockState[0]);
        });
    }

    private void roads() {
        List<Integer> camps = this.on(p -> {
            RoadNet net = RoadNet.get(p.level().getServer());
            List<RoadNet.Node> l = new ArrayList<>();
            for (RoadNet.Node n : net.nodes) {
                if (n.type >= RoadNet.CAMP && n.type <= RoadNet.QUARRY && Math.hypot(n.fx - n.x, n.fz - n.z) > 6.0) {
                    l.add(n);
                }
            }

            l.sort(java.util.Comparator.comparingDouble(n -> (n.type == RoadNet.CAMP ? 0.0 : 5000.0) + Math.hypot(n.x - net.hubX, n.z - net.hubZ)));
            return l.stream().limit(3).map(n -> net.nodes.indexOf(n)).toList();
        });
        int k = 0;
        String only = System.getProperty("dkm.only", "");
        for (int id : camps) {
            if (only.isEmpty() || only.contains("" + k)) {
                this.house(id, k);
            }

            k++;
        }
    }

    /** Мир из 1.28: дорога уже лежит сквозь кемпинг. Должна переехать, а кемпинг и земля — вернуться. */
    private void relay(int index, int k, int ref, int[] n, int[] area, int py, BlockState[] before, int hx, int y, int hz) {
        float[] px = new float[121];
        float[] pz = new float[121];
        for (int i = 0; i <= 120; i++) {
            // дом → кемпинг → парковка
            double t = i / 60.0;
            px[i] = (float)(t < 1.0 ? hx + (n[2] - hx) * t : n[2] + (n[0] - n[2]) * (t - 1.0));
            pz[i] = (float)(t < 1.0 ? hz + (n[3] - hz) * t : n[3] + (n[1] - n[3]) * (t - 1.0));
        }

        // столбики, которые стояли тут и без подъезда (ограда парковки, чужие фонари)
        String own = this.on(p -> AccessRoads.debugLeft(p.level().getServer(), px, pz));
        LOG.info("DKM-HOME до старой дороги: {}", own);
        this.check("старая дорога заказана", this.on(p -> AccessRoads.debugOld(p, ref, n[2], n[3])));
        RoadNet.Edge was = null;
        for (int i = 0; i < 320 && was == null; i++) {
            this.ctx.waitTicks(5);
            was = this.edge(ref);
        }

        this.check("старая дорога построена", was != null);
        if (was == null) {
            return;
        }

        this.ctx.waitTicks(60);
        int cut = this.cut(before, this.snap(area, py), area, py, new StringBuilder());
        RoadNet.Edge soon = this.edge(ref);
        boolean fast = soon != null && soon.n() != was.n();
        this.check("старая дорога режет кемпинг: блоков " + cut + (fast ? " (уже переложили)" : ""), cut > 10 || fast);
        this.view(k, "old", n, hx, y, hz);
        float[] xs = was.xs;
        float[] zs = was.zs;
        int old = was.id;
        this.on(p -> {
            AccessRoads.debugFix(p.level().getServer());
            return 0;
        });
        boolean moved = fast;
        for (int i = 0; i < 60 && !moved; i++) {
            this.ctx.waitTicks(20);
            RoadNet.Edge e = this.edge(ref);
            moved = e != null && (e.id != old || e.xs.length != xs.length || e.xs[e.xs.length / 2] != xs[xs.length / 2]);
        }

        RoadNet.Edge now = this.edge(ref);
        this.check("дорога переложена: было " + xs.length + ", стало " + (now == null ? -1 : now.n()), moved);
        int left = 1;
        // проехать вдоль старой и новой дороги: куски перестраиваются там, где игрок
        for (int t = 0; t < 12 && left > 0 && now != null; t++) {
            RoadNet.Edge e = t % 2 == 0 ? now : was;
            int i = (int)((t / 2 + 0.5) / 6.0 * e.n());
            this.cmd(String.format(Locale.ROOT, "tp @p %.1f %d %.1f", e.xs[i], y + 40, e.zs[i]));
            this.ctx.waitTicks(100);
            left = this.on(p -> RoadNet.get(p.level().getServer()).legacy.size());
        }

        this.check("куски перестроены, осталось " + left, left == 0);
        this.cmd("tp @p " + n[2] + " " + (n[4] + 30) + " " + n[3]);
        this.ctx.waitTicks(100);
        StringBuilder what = new StringBuilder();
        int bad = this.cut(before, this.snap(area, py), area, py, what);
        this.check("кемпинг вернулся: отличий " + bad + " " + what, bad == 0);
        String rest = this.on(p -> AccessRoads.debugLeft(p.level().getServer(), xs, zs));
        this.check("от старой дороги осталось блоков " + rest + ", до неё было " + own, rest.startsWith("0") || rest.equals(own));
        this.view(k, "new", n, hx, y, hz);
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("; (-?\\d+), (-?\\d+), (-?\\d+)").matcher(rest);
        if (m.find()) {
            double bx = Double.parseDouble(m.group(1)) + 0.5;
            double by = Double.parseDouble(m.group(2));
            double bz = Double.parseDouble(m.group(3)) + 0.5;
            this.look(bx + 9.0, by + 9.0, bz + 9.0, bx, by, bz);
            this.ctx.waitTicks(60);
            this.ctx.takeScreenshot(TestScreenshotOptions.of("home_relay_" + k + "_left").withSize(854, 480));
        }
    }

    private RoadNet.Edge edge(int ref) {
        return this.on(p -> {
            RoadNet net = RoadNet.get(p.level().getServer());
            RoadNet.Node h = AccessRoads.node(net, p.getUUID(), ref);
            return h == null || net.edgesOf(h.id).isEmpty() ? null : net.edgesOf(h.id).get(0);
        });
    }

    private int cut(BlockState[] before, BlockState[] after, int[] area, int py, StringBuilder what) {
        int cut = 0;
        for (int i = 0; i < before.length; i++) {
            if (before[i].getBlock() != after[i].getBlock() && !before[i].is(Blocks.GRASS_BLOCK) && !(before[i].is(Blocks.DIRT) && after[i].is(Blocks.GRASS_BLOCK)) && !(this.relay && (before[i].canBeReplaced() || before[i].is(Blocks.DIRT) || before[i].is(Blocks.LEAF_LITTER) || before[i].is(Blocks.RED_MUSHROOM_BLOCK) || before[i].is(Blocks.SWEET_BERRY_BUSH))) && !before[i].is(BlockTags.LEAVES) && !before[i].is(BlockTags.JUNGLE_LOGS) && !before[i].is(Blocks.VINE) && !before[i].isAir() && cut++ < 6) {
                int side = area[3] - area[1] + 1;
                what.append(before[i].getBlock()).append("→").append(after[i].getBlock()).append(" @").append(area[0] + i / 13 / side).append(' ').append(py - 3 + i % 13).append(' ').append(area[1] + i / 13 % side).append("; ");
            }
        }

        return cut;
    }

    private void view(int k, String name, int[] n, int hx, int y, int hz) {
        double dx = hx - n[2];
        double dz = hz - n[3];
        double d = Math.hypot(dx, dz);
        this.look((n[2] + hx) / 2.0 - dz / d * 34.0, y + 34.0, (n[3] + hz) / 2.0 + dx / d * 34.0, (n[2] + hx) / 2.0, y, (n[3] + hz) / 2.0);
        this.ctx.waitTicks(60);
        this.ctx.takeScreenshot(TestScreenshotOptions.of("home_relay_" + k + "_" + name).withSize(854, 480));
        this.look(n[2], y + 26.0, n[3] + 1.0, n[2], y, n[3]);
        this.ctx.waitTicks(40);
        this.ctx.takeScreenshot(TestScreenshotOptions.of("home_relay_" + k + "_" + name + "_top").withSize(854, 480));
    }

    private void house(int index, int k) {
        int[] n = this.on(p -> {
            RoadNet net = RoadNet.get(p.level().getServer());
            RoadNet.Node q = net.nodes.get(index);
            int[] b = RoadPlaces.bounds(net, q);
            return new int[]{q.x, q.z, q.fx, q.fz, q.y, q.type, b[0], b[1], b[2], b[3]};
        });
        double dx = n[2] - n[0];
        double dz = n[3] - n[1];
        double d = Math.hypot(dx, dz);
        // дом — за кемпингом, если смотреть от парковки
        int hx = (int)Math.round(n[2] + dx / d * 48.0);
        int hz = (int)Math.round(n[3] + dz / d * 48.0);
        this.cmd("tp @p " + n[2] + " " + (n[4] + 30) + " " + n[3]);
        this.ctx.waitTicks(200);
        for (int i = 0; i < 40 && !this.on(p -> p.level().hasChunk(hx >> 4, hz >> 4)); i++) {
            this.ctx.waitTicks(20);
        }

        int y = this.on(p -> p.level().getHeight(Types.MOTION_BLOCKING_NO_LEAVES, hx, hz));
        this.cmd(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:cobblestone", hx - 5, y - 4, hz - 5, hx + 5, y - 1, hz + 5));
        this.cmd(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:oak_planks hollow", hx - 4, y - 1, hz - 4, hx + 4, y + 4, hz + 4));
        // дверь — в сторону кемпинга
        boolean ew = Math.abs(dx) > Math.abs(dz);
        int ox = ew ? (dx > 0.0 ? hx - 4 : hx + 4) : hx;
        int oz = ew ? hz : dz > 0.0 ? hz - 4 : hz + 4;
        this.cmd(String.format(Locale.ROOT, "setblock %d %d %d minecraft:oak_door[half=lower]", ox, y, oz));
        this.cmd(String.format(Locale.ROOT, "setblock %d %d %d minecraft:oak_door[half=upper]", ox, y + 1, oz));
        int ref = this.on(p -> {
            BankData data = BankData.get(p.level().getServer());
            BankData.SelfBuilt s = new BankData.SelfBuilt();
            s.id = data.newId();
            s.owner = p.getUUID();
            s.inside = new BlockPos(hx, y, hz);
            s.min = new BlockPos(hx - 4, y, hz - 4);
            s.max = new BlockPos(hx + 4, y + 4, hz + 4);
            s.state = BankData.SelfBuilt.REGISTERED;
            data.selfBuilt.add(s);
            data.setDirty();
            for (AccessRoads.Home h : AccessRoads.homes(p.level().getServer(), p.getUUID())) {
                if (Math.abs(h.door().getX() - hx) < 12 && Math.abs(h.door().getZ() - hz) < 12) {
                    return h.ref();
                }
            }

            return Integer.MIN_VALUE;
        });
        int[] area = new int[]{n[2] - 9, n[3] - 9, n[2] + 9, n[3] + 9};
        // место должно быть достроено: расчистка леса под кемпинг — не порча кемпинга
        int left0 = -1;
        for (int i = 0; i < 90 && (left0 = this.on(p -> com.mavmavcat.domkredit.road.RoadService.debugPending(p.level().getServer(), n[2], n[3], 3))) > 0; i++) {
            this.ctx.waitTicks(20);
        }

        LOG.info("DKM-HOME место {}: не достроено чанков {}", index, left0);
        this.ctx.waitTicks(40);
        int py = this.on(p -> p.level().getHeight(Types.MOTION_BLOCKING_NO_LEAVES, n[2], n[3]));
        BlockState[] before = this.snap(area, py);
        if (this.relay) {
            // деревья под дорогой не вырастут обратно, а ограда у обрыва зависит от рельефа: это не вещи кемпинга
            for (int i = 0; i < before.length; i++) {
                before[i] = before[i].is(BlockTags.LOGS) && !before[i].is(Blocks.STRIPPED_SPRUCE_LOG) || before[i].is(Blocks.STONE_BRICK_WALL) ? Blocks.AIR.defaultBlockState() : before[i];
            }
        }

        if (this.relay) {
            this.relay(index, k, ref, n, area, py, before, hx, y, hz);
            return;
        }

        int rich = this.on(Wallet::have);
        String r = this.on(p -> AccessRoads.apply(p, ref));
        LOG.info("DKM-HOME место {} тип {} дом {} {} {}: {}", index, n[5], hx, y, hz, r);
        String state = "";
        for (int i = 0; i < 60 && (state.isEmpty() || state.contains("трассируется")); i++) {
            this.ctx.waitTicks(20);
            state = this.on(p -> AccessRoads.debugState(p.level().getServer()));
        }

        LOG.info("DKM-HOME проект: {}", state);
        this.on(p -> {
            AccessRoads.debugFinish(p.level().getServer());
            return 0;
        });
        if (state.equals("заявок нет")) {
            // проехать негде: дороги нет, но и деньги вернули
            int left = this.on(Wallet::have);
            this.check("проехать негде — деньги вернули: " + rich + " → " + left, left == rich);
            this.look((n[2] + hx) / 2.0, y + 70.0, (n[3] + hz) / 2.0 + 1.0, (n[2] + hx) / 2.0, y, (n[3] + hz) / 2.0);
            this.ctx.waitTicks(60);
            this.ctx.takeScreenshot(TestScreenshotOptions.of("home_road_" + k + "_no").withSize(854, 480));
            return;
        }

        // едем вдоль дороги, чтобы чанки были загружены
        boolean built = false;
        for (int i = 0; i < 40 && !built; i++) {
            this.ctx.waitTicks(40);
            built = this.on(p -> AccessRoads.node(RoadNet.get(p.level().getServer()), p.getUUID(), ref) != null);
        }

        this.check("подъезд построен: " + this.on(p -> AccessRoads.debugState(p.level().getServer())), built);
        this.ctx.waitTicks(100);
        String way = this.on(p -> {
            RoadNet net = RoadNet.get(p.level().getServer());
            RoadNet.Node h = AccessRoads.node(net, p.getUUID(), ref);
            if (h == null) {
                return "нет узла";
            }

            double min = 1.0E9;
            int len = 0;
            for (RoadNet.Edge e : net.edges) {
                if (e.a == h.id || e.b == h.id) {
                    len = e.n();
                    for (int i = 0; i < e.n(); i++) {
                        double ax = Math.max(0.0, Math.max(n[2] - 9 - e.xs[i], e.xs[i] - n[2] - 9));
                        double az = Math.max(0.0, Math.max(n[3] - 9 - e.zs[i], e.zs[i] - n[3] - 9));
                        min = Math.min(min, Math.hypot(ax, az));
                    }
                }
            }

            return String.format(Locale.ROOT, "длина %d, до кемпинга %.1f", len, min);
        });
        StringBuilder what = new StringBuilder();
        int cut = this.cut(before, this.snap(area, py), area, py, what);
        this.check("кемпинг цел: " + way + ", изменено блоков " + cut + " " + what, cut == 0 && !way.contains("до кемпинга 0.0"));
        this.look((n[2] + hx) / 2.0 - dz / d * 34.0, y + 34.0, (n[3] + hz) / 2.0 + dx / d * 34.0, (n[2] + hx) / 2.0, y, (n[3] + hz) / 2.0);
        this.ctx.waitTicks(60);
        this.ctx.takeScreenshot(TestScreenshotOptions.of("home_road_" + k + "_a").withSize(854, 480));
        this.look((n[2] + hx) / 2.0, y + 60.0, (n[3] + hz) / 2.0 + 1.0, (n[2] + hx) / 2.0, y, (n[3] + hz) / 2.0);
        this.ctx.waitTicks(40);
        this.ctx.takeScreenshot(TestScreenshotOptions.of("home_road_" + k + "_top").withSize(854, 480));
    }
}

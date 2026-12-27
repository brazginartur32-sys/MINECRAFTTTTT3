package com.mavmavcat.domkredit.test;

import com.google.gson.JsonObject;
import com.mavmavcat.domkredit.ModItems;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.bank.Wallet;
import com.mavmavcat.domkredit.client.MenuScreen;
import com.mavmavcat.domkredit.client.PhoneScreen;
import com.mavmavcat.domkredit.client.SkyClient;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import com.mavmavcat.domkredit.grid.GridService;
import com.mavmavcat.domkredit.rail.CityLife;
import com.mavmavcat.domkredit.rail.RailLine;
import com.mavmavcat.domkredit.rail.RailRoad;
import com.mavmavcat.domkredit.rail.RailService;
import com.mavmavcat.domkredit.road.RoadNet;
import com.mavmavcat.domkredit.road.RoadService;
import com.mavmavcat.domkredit.war.Kind;
import com.mavmavcat.domkredit.war.Scar;
import com.mavmavcat.domkredit.war.WarBorder;
import com.mavmavcat.domkredit.war.WarData;
import com.mavmavcat.domkredit.war.WarService;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Война: полёт всех видов, воронка и ремонт клетка в клетку, станция, политика, граница, «Игла», Штайнбург (-Ddkm.warTest). */
public class WarClientGameTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("DKM-WAR");
    private int failures;
    private TestSingleplayerContext sp;
    private ClientGameTestContext ctx;

    private void check(String what, boolean ok) {
        if (ok) {
            LOG.info("DKM-WAR OK: {}", what);
        } else {
            this.failures++;
            LOG.error("DKM-WAR FAIL: {}", what);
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

    /** Откуда видно и цель, и небо над ней: точка с чистым лучом. */
    private double[] stand(int[] at, double min, double max) {
        return this.on(p -> {
            ServerLevel l = p.level();
            double[] best = null;
            double cost = Double.MAX_VALUE;
            for (double d = min; d <= max; d += 3.0) {
                for (int a = 0; a < 24; a++) {
                    double x = at[0] + Math.cos(a * Math.PI / 12.0) * d;
                    double z = at[2] + Math.sin(a * Math.PI / 12.0) * d;
                    int top = l.getHeight(Types.MOTION_BLOCKING, (int)Math.floor(x), (int)Math.floor(z));
                    for (double y = Math.max(top + 0.5, at[1] + 3.0); y < at[1] + 34.0; y += 3.0) {
                        Vec3 e = new Vec3(x, y + 1.6, z);
                        int hits = 0;
                        for (Vec3 t : new Vec3[]{new Vec3(at[0] + 0.5, at[1] + 1.6, at[2] + 0.5), new Vec3(at[0] + 3.5, at[1] + 2.0, at[2] + 0.5), new Vec3(at[0] - 2.5, at[1] + 2.0, at[2] + 3.5), new Vec3(at[0], at[1] + 40.0, at[2])}) {
                            hits += l.clip(new net.minecraft.world.level.ClipContext(e, t, net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, p)).getType()
                                == net.minecraft.world.phys.HitResult.Type.MISS ? 0 : 1;
                        }

                        double c = hits * 100.0 + Math.abs(y - at[1] - 10.0) + (y - top > 30 ? 50.0 : 0.0);
                        if (c < cost) {
                            cost = c;
                            best = new double[]{x, y, z};
                        }
                    }
                }
            }

            return best;
        });
    }

    /** Снимок блоков вокруг точки. */
    private BlockState[] snap(int[] c, int r) {
        return this.on(p -> {
            ServerLevel l = p.level();
            BlockState[] out = new BlockState[(2 * r + 1) * (2 * r + 1) * (2 * r + 1)];
            int i = 0;
            for (int x = -r; x <= r; x++) {
                for (int y = -r; y <= r; y++) {
                    for (int z = -r; z <= r; z++) {
                        out[i++] = l.getBlockState(new BlockPos(c[0] + x, c[1] + y, c[2] + z));
                    }
                }
            }

            return out;
        });
    }

    private static int diff(BlockState[] a, BlockState[] b, int[] c, int r, String what) {
        int n = 0;
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < a.length; i++) {
            // трава под дорогой и плитой сама со временем становится землёй — это не наша работа
            // фонарь гаснет и горит сам, тростник сам растёт
            boolean lamp = a[i].getBlock() == b[i].getBlock() && (a[i].is(com.mavmavcat.domkredit.ModBlocks.STREET_LAMP) || a[i].is(net.minecraft.world.level.block.Blocks.SUGAR_CANE));
            if (a[i] != b[i] && !lamp && !(a[i].is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK) && b[i].is(net.minecraft.world.level.block.Blocks.DIRT))) {
                if (n++ < 8) {
                    int w = 2 * r + 1;
                    s.append(String.format(" [%d %d %d: %s → %s]", c[0] + i / w / w - r, c[1] + i / w % w - r, c[2] + i % w - r, a[i], b[i]));
                }
            }
        }

        LOG.info("DKM-WAR: {}: отличается {}{}", what, n, s);
        return n;
    }

    /** Пуск в точку: камера ведёт цель, снимки на подлёте, взрыв, дым, воронка. */
    private void strike(Kind k, int scar, int[] at, double ex, double ey, double ez, String name) {
        this.on(p -> {
            WarService.debugStrike(p.level(), k, scar, at[0], at[1], at[2], "проверка");
            return 0;
        });
        int shots = 0;
        double last = Double.MAX_VALUE;
        for (int i = 0; i < 900; i++) {
            Vec3 w = this.on(p -> WarService.debugWhere(p.level().getGameTime()));
            if (w == null) {
                break;
            }

            if (shots == 0) {
                // портрет в полёте: камера впереди и сбоку
                Vec3 n = this.on(p -> WarService.debugWhere(p.level().getGameTime() + 4L));
                Vec3 v = n == null ? Vec3.ZERO : n.subtract(w);
                double way = Math.hypot(w.x - at[0], w.z - at[2]);
                if (way < 230.0 && way > 40.0 && v.length() > 0.5) {
                    Vec3 side = new Vec3(-v.z, 0.0, v.x).normalize();
                    Vec3 f = v.normalize();
                    double m = k == Kind.BALLISTIC ? 11.0 : 6.5;
                    Vec3 cam = n.add(side.scale(m * 0.8)).add(f.scale(m * 0.75)).add(0.0, k == Kind.BALLISTIC ? -4.0 : 1.2, 0.0);
                    this.look(cam.x, cam.y, cam.z, n.x, n.y + 1.6, n.z);
                    this.ctx.waitTicks(3);
                    this.ctx.takeScreenshot("war_" + name + "_0portrait");
                    shots++;
                    continue;
                }
            }

            double d = Math.sqrt(Math.pow(w.x - ex, 2) + Math.pow(w.y - ey, 2) + Math.pow(w.z - ez, 2));
            double left = Math.sqrt(Math.pow(w.x - at[0], 2) + Math.pow(w.y - at[1], 2) + Math.pow(w.z - at[2], 2));
            if (left < 26.0) {
                this.look(ex, ey, ez, at[0], at[1], at[2]);
            } else {
                this.look(ex, ey, ez, w.x, w.y, w.z);
            }

            this.ctx.waitTicks(1);
            if (shots == 1 && (d < 75.0 || d > last && d < 200.0)) {
                shots++;
                this.ctx.takeScreenshot("war_" + name + "_1near");
            }

            last = d;
        }

        this.look(ex, ey, ez, at[0], at[1], at[2]);
        this.ctx.waitTicks(3);
        this.ctx.takeScreenshot("war_" + name + "_2boom");
        this.ctx.waitTicks(22);
        this.ctx.takeScreenshot("war_" + name + "_3smoke");
    }

    private int scars() {
        return this.on(p -> (int)WarData.get(p.level().getServer()).scars.stream().filter(s -> s.kind != Scar.CAMP).count());
    }

    private boolean press(String text) {
        boolean ok = this.ctx.computeOnClient(mc -> {
            if (mc.screen instanceof MenuScreen s) {
                for (var w : s.children()) {
                    if (w instanceof Button b && b.active && b.getMessage().getString().contains(text)) {
                        b.onPress(null);
                        return true;
                    }
                }
            }

            return false;
        });
        this.ctx.waitTicks(12);
        return ok;
    }

    private void phone(String name, float... scroll) {
        this.ctx.setScreen(PhoneScreen::new);
        this.ctx.runOnClient(mc -> ((PhoneScreen)mc.screen).debugOpen("WAR"));
        this.ctx.waitTicks(70);
        this.ctx.takeScreenshot("war_phone_" + name);
        for (float s : scroll) {
            this.ctx.runOnClient(mc -> ((PhoneScreen)mc.screen).debugScroll(s));
            this.ctx.waitTicks(3);
            this.ctx.takeScreenshot("war_phone_" + name + "_" + (int)s);
        }

        this.ctx.runOnClient(mc -> mc.setScreen(null));
    }

    private JsonObject json() {
        return this.on(WarService::json);
    }

    @Override
    public void runTest(ClientGameTestContext ctx) {
        if (System.getProperty("dkm.warTest") == null) {
            return;
        }

        this.ctx = ctx;
        String seed = System.getProperty("dkm.seed", "777");
        ctx.runOnClient(mc -> {
            mc.options.renderDistance().set(10);
            mc.options.simulationDistance().set(6);
        });
        try (TestSingleplayerContext world = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(seed)).create()) {
            this.sp = world;
            ctx.waitTicks(100);
            this.cmd("gamemode creative @p");
            this.cmd("time set 2000");
            this.cmd("gamerule advance_time false");
            this.cmd("gamerule spawn_mobs false");
            // трава, тростник и листва сами меняются — сверять блоки они только мешают
            this.cmd("gamerule random_tick_speed 0");
            this.cmd("effect give @p minecraft:resistance infinite 5 true");
            boolean ready = false;
            for (int i = 0; i < 160 && !ready; i++) {
                ctx.waitTicks(60);
                ready = world.getServer().computeOnServer(s -> GridService.ready(s) && RoadService.ready(s) != null && RailService.line() != null);
            }

            this.check("мир готов: дороги, станция, электричка", ready);
            if (!ready) {
                return;
            }

            String mode = System.getProperty("dkm.warTest");
            this.gate();
            if (mode.contains("4")) {
                this.finished();
            }

            WarService.testing = true;
            WarService.noDefence = true;
            if (mode.contains("1")) {
                this.home();
            }

            if (mode.contains("2")) {
                this.targets();
            }

            if (mode.contains("3")) {
                this.talks();
            }

            if (mode.contains("5")) {
                this.raid();
            }

            if (mode.contains("1") || mode.contains("3")) {
                this.city();
                this.politics();
            }
        } finally {
            WarService.testing = false;
            WarService.noDefence = false;
        }

        LOG.info("DKM-WAR: ОШИБОК: {}", this.failures);
    }

    // ------------------------------------------------------------------ готовность

    /** Пока стройка не закончена, войну не начать ни командой, ни случаем. */
    private void gate() {
        String why = this.on(p -> WarService.missing(p.level().getServer()));
        LOG.info("DKM-WAR: не готово: {}", why);
        this.check("стройка ещё идёт — войны нет: " + why, why != null && why.contains("%"));
        this.cmd("dkwar start foreign");
        this.ctx.waitTicks(5);
        this.check("команда не начала войну раньше времени", this.on(p -> WarService.phase(p.level().getServer())) == WarData.PEACE);
        for (String c : new String[]{"война", "war", "dkwar"}) {
            int ok = this.on(p -> {
                var d = p.level().getServer().getCommands().getDispatcher();
                return d.getRoot().getChild(c) != null && d.getRoot().getChild(c).canUse(p.createCommandSourceStack()) ? 1 : 0;
            });
            this.check("команда /" + c + " доступна хозяину мира", ok == 1);
        }

        this.phone("wait");
    }

    /** Всё достраивается само, без игрока рядом: ждём ста процентов. */
    private void finished() {
        this.ctx.runOnClient(mc -> {
            mc.options.renderDistance().set(2);
            mc.options.simulationDistance().set(5);
        });
        long from = System.currentTimeMillis();
        String last = "";
        while (System.currentTimeMillis() - from < 1200000L) {
            this.rest(100);
            String why = this.on(p -> WarService.missing(p.level().getServer()));
            if (why == null) {
                break;
            }

            if (!why.equals(last)) {
                last = why;
                LOG.info("DKM-WAR: через {} с (тиков {}): {}", (System.currentTimeMillis() - from) / 1000L, this.on(p -> p.level().getServer().getTickCount()), why);
            }
        }

        this.check("страна достроилась сама за " + (System.currentTimeMillis() - from) / 1000L + " с, тиков " + this.on(p -> p.level().getServer().getTickCount()), this.on(p -> WarService.missing(p.level().getServer())) == null);
        this.cmd("война начать штайнбург");
        this.ctx.waitTicks(5);
        this.check("теперь /война начать работает", this.on(p -> WarService.phase(p.level().getServer())) == WarData.WAR);
        this.cmd("война мир");
        this.ctx.waitTicks(5);
        this.check("/война мир — мир", this.on(p -> WarService.phase(p.level().getServer())) == WarData.PEACE);
    }

    // ------------------------------------------------------------------ новые цели

    /** Удар по месту: снимок, взрыв, картинка, ремонт, сверка. */
    private void hit(String name, Kind k, int scar, int[] at, int min) {
        if (at == null) {
            this.check(name + ": цели такого вида нет", false);
            return;
        }

        LOG.info("DKM-WAR: {} — цель {}", name, java.util.Arrays.toString(at));
        this.cmd("time set 2500");
        this.look(at[0] - 26, at[1] + 16, at[2] - 22, at[0], at[1], at[2]);
        this.rest(220);
        double[] eye = this.stand(at, 24.0, 36.0);
        this.look(eye[0], eye[1], eye[2], at[0], at[1], at[2]);
        this.ctx.waitTicks(60);
        int r = 25;
        BlockState[] was = this.snap(at, r);
        for (int i = 0; i < 8; i++) {
            // вода сама дотекает, стройка рядом заканчивается — ждём, пока всё встанет
            this.ctx.waitTicks(60);
            BlockState[] next = this.snap(at, r);
            int flow = diff(was, next, at, r, name + " без ударов");
            was = next;
            if (flow == 0) {
                break;
            }
        }

        this.strike(k, scar, at, eye[0], eye[1], eye[2], name);
        this.ctx.waitTicks(30);
        BlockState[] hole = this.snap(at, r);
        int broken = diff(was, hole, at, r, name + " выбито");
        this.check(name + ": разрушение заметное (" + broken + ")", broken >= min);
        double[] by = this.stand(at, 15.0, 22.0);
        this.look(by[0], by[1], by[2], at[0], at[1], at[2]);
        this.ctx.waitTicks(40);
        this.ctx.takeScreenshot("war_hole_" + name);
        this.cmd("time add 14000");
        this.draw(false);
        for (int i = 0; i < 120 && this.scars() > 0; i++) {
            this.ctx.waitTicks(10);
        }
        this.draw(true);

        this.ctx.waitTicks(20);
        int left = diff(was, this.snap(at, r), at, r, name + " после ремонта");
        this.check(name + ": всё вернулось блок в блок (" + left + ")", this.scars() == 0 && left == 0);
        this.cmd("time set 2500");
    }

    private void targets() {
        this.cmd("gamemode spectator @p");
        int[] hub = this.on(p -> {
            RoadNet n = RoadService.ready(p.level().getServer());
            return new int[]{n.hubX, n.hubY, n.hubZ};
        });
        this.look(hub[0], hub[1] + 14, hub[2], hub[0] + 40, hub[1], hub[2]);
        this.rest(200);
        // дом игрока
        this.cmd("gamemode creative @p");
        int id = this.on(p -> {
            Wallet.earn(p, 20000, "проверка");
            LOG.info("DKM-WAR: {}", BankService.buy(p, com.mavmavcat.domkredit.house.HouseType.byIndex(1), true, 0, 0, -1));
            var l = com.mavmavcat.domkredit.bank.BankData.get(p.level().getServer()).houses;
            return l.isEmpty() ? -1 : l.get(l.size() - 1).id;
        });
        boolean placed = false;
        for (int i = 0; i < 40 && !placed; i++) {
            int x = hub[0] + (int)(Math.cos(i * 0.9) * (70 + i * 9));
            int z = hub[2] + (int)(Math.sin(i * 0.9) * (70 + i * 9));
            boolean dry = this.on(p -> {
                for (int[] q : new int[][]{{0, 0}, {26, 0}, {-26, 0}, {0, 26}, {0, -26}}) {
                    p.level().getChunk(x + q[0] >> 4, z + q[1] >> 4);
                    int y = p.level().getHeight(Types.WORLD_SURFACE, x + q[0], z + q[1]) - 1;
                    if (!p.level().getFluidState(new BlockPos(x + q[0], y, z + q[1])).isEmpty()) {
                        return false;
                    }
                }

                return true;
            });
            if (!dry) {
                continue;
            }

            placed = this.on(p -> {
                p.level().getChunk(x >> 4, z >> 4);
                BlockPos g = new BlockPos(x, p.level().getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
                p.teleportTo(p.level(), x + 0.5, g.getY() + 1, z - 3.5, java.util.Set.of(), 0.0F, 0.0F, false);
                for (int k = 0; k < p.getInventory().getContainerSize(); k++) {
                    ItemStack it = p.getInventory().getItem(k);
                    if (it.is(ModItems.HOUSE_DEED)) {
                        p.getInventory().setItem(k, ItemStack.EMPTY);
                        p.setItemInHand(InteractionHand.MAIN_HAND, it);
                        var c = new net.minecraft.world.item.context.UseOnContext(p, InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(g), net.minecraft.core.Direction.UP, g, false));
                        it.useOn(c);
                        p.getMainHandItem().useOn(c);
                        break;
                    }
                }

                return com.mavmavcat.domkredit.bank.BankData.get(p.level().getServer()).house(id).placed;
            });
            this.ctx.waitTicks(3);
        }

        this.check("дом игрока стоит", placed);
        for (int i = 0; i < 150 && this.on(p -> com.mavmavcat.domkredit.house.BuildManager.isBuilding(id)); i++) {
            this.ctx.waitTicks(20);
        }

        this.cmd("gamemode spectator @p");
        this.ctx.waitTicks(60);
        int[] h = this.on(p -> WarService.debugTarget(p.level().getServer(), Scar.HOME));
        this.check("дом игрока — среди целей", h != null);
        if (h != null) {
            this.hit("home", Kind.CRUISE, Scar.HOME, h, 60);
            this.check("дом цел по чертежу", this.on(p -> com.mavmavcat.domkredit.house.BuildManager.damage(p.level(), com.mavmavcat.domkredit.bank.BankData.get(p.level().getServer()).house(id))) == 0);
            this.check("полиция не ищет вандалов", this.on(p -> com.mavmavcat.domkredit.law.LawService.debugCraters(id)) <= 0);
            this.hit("homeBig", Kind.BALLISTIC, Scar.HOME, h, 120);
            this.check("дом цел по чертежу и после баллистики", this.on(p -> com.mavmavcat.domkredit.house.BuildManager.damage(p.level(), com.mavmavcat.domkredit.bank.BankData.get(p.level().getServer()).house(id))) == 0);
            // свист над крышей: цель далеко за домом
            this.over(h);
        }

        int[] y = null;
        for (int i = 0; i < 6 && y == null; i++) {
            this.ctx.waitTicks(20);
            y = this.on(p -> WarService.debugTarget(p.level().getServer(), Scar.YARD));
        }

        this.hit("beside", Kind.SHAHED, Scar.YARD, y, 40);
        // обломки сбитого
        this.look(h[0] - 30, h[1] + 24, h[2] - 30, h[0], h[1] + 10, h[2]);
        this.on(p -> {
            WarService.debugOver(p.level(), Kind.SHAHED, h[0] + 40, h[1], h[2] + 40, null);
            return 0;
        });
        for (int i = 0; i < 700; i++) {
            Vec3 w = this.on(p -> WarService.debugWhere(p.level().getGameTime()));
            if (w == null || Math.hypot(w.x - h[0], w.z - h[2]) < 90.0) {
                break;
            }

            this.ctx.waitTicks(1);
        }

        this.on(p -> {
            WarService.debugDown(p.level(), 3L);
            return 0;
        });
        this.ctx.waitTicks(8);
        this.ctx.takeScreenshot("war_debris_fall");
        for (int i = 0; i < 40 && this.on(p -> WarService.debugFlying()) > 0; i++) {
            this.ctx.waitTicks(5);
        }

        this.ctx.waitTicks(10);
        int fell = this.on(p -> (int)WarData.get(p.level().getServer()).scars.stream().filter(q -> q.kind == Scar.DEBRIS).count());
        LOG.info("DKM-WAR: обломков упало {}", fell);
        this.ctx.takeScreenshot("war_debris");
        this.cmd("time add 12000");
        this.draw(false);
        for (int i = 0; i < 60 && this.scars() > 0; i++) {
            this.ctx.waitTicks(10);
        }
        this.draw(true);

        this.check("обломки убрали", this.scars() == 0);
        this.hit("camp", Kind.JET, Scar.PLACE, this.on(p -> WarService.debugTarget(p.level().getServer(), Scar.PLACE)), 40);
        this.hit("lake", Kind.GLIDE, Scar.LAKE, this.far(Scar.LAKE), 30);
        int[] tower = this.far(Scar.TOWER);
        // пути далеко: сперва летим вдоль них, пока под рельсами не окажется земля
        int[] rail = null;
        for (int i = 0; i < 6 && rail == null; i++) {
            double from = 260.0 + i * 170.0;
            double[] q = this.on(p -> {
                var r = RailService.line().route;
                return r.at(r.stops[0].s() + from);
            });
            this.look(q[0] - 14, q[1] + 26, q[2] - 14, q[0], q[1], q[2]);
            this.rest(200);
            rail = this.on(p -> WarService.debugTarget(p.level().getServer(), Scar.RAIL));
        }

        this.hit("rail", Kind.CRUISE, Scar.RAIL, rail, 60);
        if (tower != null) {
            this.look(tower[0] - 26, tower[1] + 6, tower[2] - 22, tower[0], tower[1], tower[2]);
            this.rest(200);
            int before = this.on(p -> com.mavmavcat.domkredit.power.Network.mobile(p.level(), p.blockPosition()).level());
            this.on(p -> {
                WarService.debugStrike(p.level(), Kind.BALLISTIC, Scar.TOWER, tower[0], tower[1], tower[2], "вышка");
                return 0;
            });
            for (int i = 0; i < 100 && this.on(p -> WarService.debugFlying()) > 0; i++) {
                this.ctx.waitTicks(5);
            }

            this.ctx.waitTicks(20);
            var after = this.on(p -> com.mavmavcat.domkredit.power.Network.mobile(p.level(), p.blockPosition()));
            this.check("вышку разбили — связь просела: " + before + " → " + after.level() + " (" + after.where() + ")", after.level() < before);
            this.ctx.takeScreenshot("war_tower_down");
            this.cmd("time add 14000");
            this.draw(false);
            for (int i = 0; i < 100 && this.scars() > 0; i++) {
                this.ctx.waitTicks(10);
            }
            this.draw(true);

            int back = this.on(p -> com.mavmavcat.domkredit.power.Network.mobile(p.level(), p.blockPosition()).level());
            this.check("вышку подняли — связь вернулась: " + back, back >= before);
        }

        this.hit("tower", Kind.BALLISTIC, Scar.TOWER, tower, 60);
    }

    /** Цель, до которой надо сперва долететь: чанки там ещё не загружены. */
    private int[] far(int kind) {
        int[] t = this.on(p -> WarService.debugTarget(p.level().getServer(), kind));
        if (t != null) {
            this.look(t[0] - 20, t[1] + 20, t[2] - 20, t[0], t[1], t[2]);
            this.rest(300);
            t = this.on(p -> WarService.debugTarget(p.level().getServer(), kind));
        }

        return t;
    }

    private void over(int[] h) {
        this.look(h[0], h[1] + 3, h[2] - 14, h[0], h[1] + 30, h[2] + 40);
        this.ctx.waitTicks(40);
        double[] e = this.on(p -> {
            RailLine l = RailService.line();
            double[] b = RailRoad.point(l.route, RailRoad.barrierS(l.route), 0.0);
            double n = Math.hypot(b[0] - h[0], b[2] - h[2]);
            return new double[]{(b[0] - h[0]) / n, (b[2] - h[2]) / n};
        });
        for (Kind k : new Kind[]{Kind.CRUISE, Kind.BALLISTIC, Kind.GLIDE}) {
            this.on(p -> {
                WarService.debugOver(p.level(), k, (int)(h[0] - e[0] * 240.0), h[1], (int)(h[2] - e[1] * 240.0), new double[]{h[0], h[1], h[2]});
                return 0;
            });
            int loud = 0;
            double near = 1.0E9;
            boolean shot = false;
            for (int i = 0; i < 900; i++) {
                Vec3 w = this.on(p -> WarService.debugWhere(p.level().getGameTime()));
                if (w == null) {
                    break;
                }

                double q = Math.hypot(w.x - h[0], w.z - h[2]);
                near = Math.min(near, q);
                if (q < 160.0) {
                    loud = Math.max(loud, this.ctx.computeOnClient(mc -> SkyClient.debugWhistle()));
                }

                if (!shot && q < 45.0) {
                    shot = true;
                    this.look(h[0], h[1] + 3, h[2] - 14, w.x, w.y, w.z);
                    this.ctx.waitTicks(2);
                    this.ctx.takeScreenshot("war_over_" + k.name().toLowerCase(Locale.ROOT));
                }

                this.ctx.waitTicks(1);
            }

            this.check(k.title + " прошла над домом (в " + (int)near + " блоках от середины), свист " + loud + " %", near < 16.0 && loud >= 30);
        }

        this.cmd("time add 12000");
        this.ctx.waitTicks(40);
        this.on(p -> {
            // далеко, чанков нет — воронки закрылись сами
            return 0;
        });
    }

    // ------------------------------------------------------------------ настоящий налёт

    /** Не постановка, а как в игре: волны, ПВО, зенитки, обломки, посты. Ночью и днём, у нас и у соседей. */
    private void raid() {
        WarService.testing = false;
        WarService.noDefence = false;
        WarService.alone = true;
        this.cmd("gamemode creative @p");
        int[] hub = this.on(p -> {
            RoadNet n = RoadService.ready(p.level().getServer());
            return new int[]{n.hubX, n.hubY, n.hubZ};
        });
        int[] city = this.on(p -> {
            Vec3 v = com.mavmavcat.domkredit.rail.CityFront.center();
            return v == null ? null : new int[]{(int)v.x, (int)v.y, (int)v.z};
        });
        this.cmd("dkwar start foreign");
        this.quiet();
        String[][] rounds = {{"night", "18000", "wave salvo"}, {"day", "3000", "wave cruise"}, {"dusk", "13200", "wave shahed"}, {"city", "18500", "wave salvo"}};
        String only = System.getenv("DKM_WAR_ROUND");
        for (String[] r : rounds) {
            if (only != null && !only.contains(r[0])) {
                continue;
            }

            int[] at = r[0].equals("city") ? city : hub;
            if (at == null) {
                continue;
            }

            this.cmd("time set " + r[1]);
            this.on(p -> {
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
                return 0;
            });
            int top = this.on(p -> {
                p.level().getChunk(at[0] >> 4, at[2] >> 4);
                return p.level().getHeight(Types.MOTION_BLOCKING, at[0], at[2]);
            });
            double ey = top + 12.0;
            this.look(at[0], ey, at[2], at[0] + 40, top, at[2] + 20);
            this.rest(220);
            this.quiet();
            long posts = this.on(p -> com.mavmavcat.domkredit.rail.Messenger.get(p.level().getServer()).next);
            for (int i = 0; i < 6 && !this.on(p -> WarService.alert(r[0].equals("city"))); i++) {
                this.cmd("dkwar " + r[2]);
                this.ctx.waitTicks(3);
            }

            this.check(r[0] + ": сирена", this.on(p -> WarService.alert(p)));
            int shots = 0;
            int guns = 0;
            int most = 0;
            int last = -100;
            int t = 0;
            this.draw(false);
            for (; t < 5200 && this.on(p -> WarService.alert(p)); t += 2) {
                Vec3 w = this.on(p -> WarService.debugNear(p.getX(), p.getZ(), p.level().getGameTime()));
                most = Math.max(most, this.on(p -> WarService.debugFlying()));
                guns = Math.max(guns, this.ctx.computeOnClient(mc -> SkyClient.debugGuns()));
                if (w != null) {
                    double d = Math.sqrt(Math.pow(w.x - at[0], 2) + Math.pow(w.y - ey, 2) + Math.pow(w.z - at[2], 2));
                    this.look(at[0], ey, at[2], w.x, w.y - (d < 170.0 ? d * 0.12 : 0.0), w.z);
                    if (d < 170.0 && shots < 9 && t - last > 34) {
                        last = t;
                        this.draw(true);
                        this.ctx.waitTicks(3);
                        this.ctx.takeScreenshot("war_raid_" + r[0] + "_" + shots++);
                        this.draw(false);
                    }
                }

                this.ctx.waitTicks(2);
            }

            LOG.info("DKM-WAR: налёт {}: длился {} с, разом в небе {}, трассеров {}, разрушений {}", r[0], t / 20, most, guns, this.scars());
            this.check(r[0] + ": отбой прозвучал", !this.on(p -> WarService.alert(p)));
            this.check(r[0] + ": зенитки стреляли (" + guns + ")", guns > 0);
            this.rest(700);
            this.draw(true);
            this.ctx.waitTicks(5);
            for (String q : this.on(p -> {
                List<String> l = new ArrayList<>();
                for (var m : com.mavmavcat.domkredit.rail.Messenger.get(p.level().getServer()).posts) {
                    if (com.mavmavcat.domkredit.rail.Messenger.debugId(m) >= posts) {
                        l.add("[" + com.mavmavcat.domkredit.rail.Messenger.channelName(com.mavmavcat.domkredit.rail.Messenger.debugChannel(m)) + "] " + com.mavmavcat.domkredit.rail.Messenger.debugText(m));
                    }
                }

                return l;
            })) {
                LOG.info("DKM-WAR ПОСТ {}: {}", r[0], q);
            }

            this.phone("raid_" + r[0], 160.0F, 330.0F);
        }

        if (only != null && only.contains("far") && city != null) {
            this.look(city[0], city[1] + 30.0, city[2], city[0] + 10, city[1], city[2]);
            this.ctx.waitTicks(90);
        }

        this.sleep(hub);
        this.cmd("dkwar stop");
        WarService.alone = false;
        WarService.testing = true;
        WarService.noDefence = true;
    }

    /** Пока смотреть не на что, кадры не рисуем: программный рендер — самое медленное во всём тесте. */
    private void draw(boolean on) {
        this.ctx.runOnClient(mc -> mc.noRender = !on);
    }

    /** Долгое ожидание без кадров; в конце — немного с ними, чтобы дорисовались чанки. */
    private void rest(int ticks) {
        this.draw(false);
        this.ctx.waitTicks(ticks - 12);
        this.draw(true);
        this.ctx.waitTicks(12);
    }

    /** Сами по себе волны пусть не начинаются. */
    private void quiet() {
        this.on(p -> {
            WarData d = WarData.get(p.level().getServer());
            d.nextWave = BankService.now(p.level().getServer()) + 23000L;
            d.meetAt = 0L;
            return 0;
        });
    }

    /** Сирена поднимает с кровати; лечь снова можно, но утро не наступает до отбоя. */
    private void sleep(int[] hub) {
        this.cmd("time set 18000");
        BlockPos bed = this.on(p -> {
            // из Штайнбурга сюда далеко: без чанка высота земли — дно мира, и кровать оказалась бы в камне
            p.level().getChunk(hub[0] + 3 >> 4, hub[2] + 3 >> 4);
            BlockPos b = new BlockPos(hub[0] + 3, p.level().getHeight(Types.MOTION_BLOCKING, hub[0] + 3, hub[2] + 3) + 1, hub[2] + 3);
            var st = net.minecraft.world.level.block.Blocks.RED_BED.defaultBlockState();
            var side = net.minecraft.world.level.block.BedBlock.FACING;
            p.level().setBlock(b.below(), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
            p.level().setBlock(b.below().north(), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
            p.level().setBlock(b, st.setValue(side, net.minecraft.core.Direction.NORTH), 18);
            p.level().setBlock(b.north(), st.setValue(side, net.minecraft.core.Direction.NORTH).setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD), 18);
            p.teleportTo(p.level(), b.getX() + 1.5, b.getY(), b.getZ() + 0.5, java.util.Set.of(), 0.0F, 0.0F, false);
            return b.north();
        });
        LOG.info("DKM-WAR: кровать {}", bed);
        this.ctx.waitTicks(40);
        this.on(p -> {
            // сон сам может позвать сирену — здесь это лишнее
            WarData.get(p.level().getServer()).pauseUntil = BankService.now(p.level().getServer()) + 10000L;
            return p.startSleepInBed(bed).left().isPresent();
        });
        this.check("лёг спать", this.on(p -> p.isSleeping()));
        String why = this.on(p -> p.isSleeping() ? "" : String.valueOf(p.startSleepInBed(bed).left().orElse(null)));
        LOG.info("DKM-WAR: почему не лёг: «{}»", why);
        this.on(p -> WarData.get(p.level().getServer()).pauseUntil = 0L);
        this.cmd("dkwar wave shahed");
        this.ctx.waitTicks(2);
        boolean here = this.on(p -> WarService.alert(p));
        for (int i = 0; i < 8 && !here; i++) {
            this.cmd("dkwar wave shahed");
            this.ctx.waitTicks(2);
            here = this.on(p -> WarService.alert(p));
        }

        this.check("сирена подняла с кровати (тревога " + here + ")", here && !this.on(p -> p.isSleeping()));
        this.ctx.takeScreenshot("war_woken");
        this.on(p -> p.startSleepInBed(bed).left().isPresent());
        this.check("в тревогу можно лечь снова", this.on(p -> p.isSleeping()));
        long was = this.on(p -> BankService.now(p.level().getServer()));
        this.rest(130);
        this.check("пока тревога, ночь не проматывается", this.on(p -> BankService.now(p.level().getServer())) - was < 400L);
        this.on(p -> {
            p.stopSleepInBed(true, true);
            p.level().removeBlock(bed, false);
            p.level().removeBlock(bed.south(), false);
            return 0;
        });
    }

    // ------------------------------------------------------------------ переговоры, исходы, голоса

    private void talks() {
        List<String> all = this.on(p -> WarService.debugPhrases(p.level().getServer()));
        int bad = 0;
        for (String t : all) {
            LOG.info("DKM-WAR ФРАЗА: {}", t);
            if (t.contains("{") || t.contains("}") || t.contains("[") || t.contains("]") || t.contains("null")) {
                bad++;
                LOG.error("DKM-WAR FAIL: скобки во фразе: {}", t);
            }
        }

        this.check("фраз о политике " + all.size() + ", с ошибками " + bad, bad == 0 && all.size() > 200);
        for (int id = 0; id < 12; id++) {
            int n = id;
            String name = this.on(p -> WarService.debugEnd(p.level().getServer(), n));
            this.ctx.waitTicks(3);
            String past = this.on(p -> {
                WarData d = WarData.get(p.level().getServer());
                return d.phase + " " + d.history.get(d.history.size() - 1) + ", отношения " + com.mavmavcat.domkredit.rail.Country.get(p.level().getServer()).relations;
            });
            this.check("исход «" + name + "»: " + past, past.startsWith("0 ") && past.contains(name));
        }

        String[] plans = {"мир", "удар сразу", "ждать людей", "сорвать", "продлить"};
        int[] want = {WarData.PEACE, WarData.WAR, WarData.WAR, WarData.WAR, WarData.TRUCE};
        for (int i = 0; i < plans.length; i++) {
            int n = i;
            this.on(p -> {
                WarService.debugSky();
                WarService.debugPlan(p.level().getServer(), n);
                return 0;
            });
            int phase = this.on(p -> WarService.phase(p.level().getServer()));
            long wait = this.on(p -> WarData.get(p.level().getServer()).ambush);
            this.check("перемирие «" + plans[i] + "»: фаза " + phase + ", засада " + (wait > 0L) + ", тревога " + this.on(p -> WarService.alert(false)), phase == want[i] && wait > 0L == (i == 2) && this.on(p -> WarService.alert(false)) == (i == 1 || i == 3));
        }

        // засада: белый день и толпа вокруг игрока
        this.cmd("time set 2500");
        this.ctx.waitTicks(30);
        int born = this.on(p -> {
            WarService.debugSky();
            WarService.debugPlan(p.level().getServer(), 2);
            int k = 0;
            for (int i = 0; i < 6; i++) {
                var v = net.minecraft.world.entity.EntityType.VILLAGER.create(p.level(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
                v.setInvulnerable(true);
                // безымянных у дороги не пускает MobFence
                v.setCustomName(net.minecraft.network.chat.Component.literal("Прохожий"));
                v.setPos(p.getX() + i * 0.5, p.getY() + 2.0, p.getZ() + 3);
                v.setNoAi(true);
                v.setNoGravity(true);
                v.addTag("dkm_crowd");
                k += p.level().addFreshEntity(v) ? 1 : 0;
            }

            return k;
        });
        this.ctx.waitTicks(70);
        LOG.info("DKM-WAR: толпа {}, {}", born, this.on(p -> {
            WarData d = WarData.get(p.level().getServer());
            return "сейчас рядом " + p.level().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, p.getBoundingBox().inflate(40.0)).size() + ", фаза " + d.phase + ", засада " + d.ambush + ", час "
                + Math.floorMod(BankService.now(p.level().getServer()), 24000L) + ", игрок " + p.blockPosition() + ", за границей " + com.mavmavcat.domkredit.rail.Country.foreignAt(p.getX(), p.getZ());
        }));
        this.check("собрались люди — прилетело накопленное", this.on(p -> WarService.alert(false)) && this.on(p -> WarData.get(p.level().getServer()).ambush) == 0L);
        this.cmd("kill @e[tag=dkm_crowd]");
        java.util.Set<String> met = new java.util.TreeSet<>();
        for (int i = 0; i < 40; i++) {
            long k = i * 7919L;
            met.add(this.on(p -> {
                WarService.debugSky();
                WarData d = WarData.get(p.level().getServer());
                d.energyUntil = d.nightUntil = d.corridorUntil = 0L;
                String r = WarService.debugMeeting(p.level().getServer(), k);
                return r.substring(0, 6) + (d.energyUntil > 0L ? " энергия" : "") + (d.nightUntil > 0L ? " ночь" : "") + (d.corridorUntil > 0L ? " коридор" : "") + (WarService.alert(false) || WarService.alert(true) ? " удар" : "");
            }));
        }

        this.check("исходов у встреч: " + met, met.size() >= 6);
        this.on(p -> {
            WarService.debugSky();
            WarData.get(p.level().getServer()).phase = WarData.WAR;
            return 0;
        });
        // голоса жителей
        java.util.Set<String> said = new java.util.HashSet<>();
        for (int i = 0; i < 400; i++) {
            int n = i;
            String t = this.on(p -> WarService.phrase(p, n));
            if (t != null) {
                said.add(t);
            }
        }

        this.check("разных мнений о войне: " + said.size(), said.size() > 20);
        this.ctx.setScreen(PhoneScreen::new);
        this.ctx.runOnClient(mc -> ((PhoneScreen)mc.screen).debugOpen("MSG"));
        this.ctx.waitTicks(60);
        this.ctx.takeScreenshot("war_messenger");
        this.ctx.runOnClient(mc -> mc.setScreen(null));
        this.phone("talks", 120.0F, 260.0F, 420.0F);
        this.cmd("dkwar stop");
        this.ctx.waitTicks(5);
        this.draw(false);
        for (int i = 0; i < 200 && this.scars() > 0; i++) {
            this.cmd("time add 3000");
            this.ctx.waitTicks(10);
        }
        this.draw(true);
    }

    // ------------------------------------------------------------------ дома

    private void home() {
        int[] hub = this.on(p -> {
            RoadNet n = RoadService.ready(p.level().getServer());
            return new int[]{n.hubX, n.hubY, n.hubZ};
        });
        this.cmd("gamemode spectator @p");
        this.look(hub[0], hub[1] + 14, hub[2], hub[0] + 40, hub[1], hub[2]);
        this.rest(300);
        int[] road = this.on(p -> WarService.debugTarget(p.level().getServer(), Scar.ROAD));
        LOG.info("DKM-WAR: дорога {}", java.util.Arrays.toString(road));
        // смотрим с высоты в стороне
        double[] eye = this.stand(road, 20.0, 34.0);
        double ex = eye[0];
        double ey = eye[1];
        double ez = eye[2];
        this.look(ex, ey, ez, road[0], road[1], road[2]);
        this.rest(200);
        BlockState[] was = this.snap(road, 25);
        Kind[] kinds = new Kind[]{Kind.SHAHED, Kind.JET, Kind.CRUISE, Kind.GLIDE, Kind.BALLISTIC, Kind.CLUSTER};
        for (Kind k : kinds) {
            boolean night = k == Kind.SHAHED;
            this.cmd("time set " + (night ? 18000 : 2000));
            this.strike(k, Scar.ROAD, road, ex, ey, ez, k.name().toLowerCase(Locale.ROOT));
            this.check(k.title + ": воронка появилась", this.scars() == 1);
            BlockState[] hole = this.snap(road, 25);
            int broken = diff(was, hole, road, 25, k.title + " выбил");
            this.check(k.title + ": разрушение заметное (" + broken + ")", broken > 40);
            if (k == Kind.CRUISE) {
                this.on(p -> {
                    WarData.get(p.level().getServer()).scars.forEach(s -> s.fixAt = BankService.now(p.level().getServer()));
                    WarData.get(p.level().getServer()).scars.forEach(s -> s.fixEnd = s.fixAt + 100L);
                    return 0;
                });
                double[] by = this.stand(road, 11.0, 15.0);
                this.look(by[0], by[1], by[2], road[0], road[1], road[2]);
                this.cmd("time add 45");
                this.ctx.waitTicks(80);
                this.ctx.takeScreenshot("war_repair");
            }

            if (night) {
                this.cmd("time set 2000");
                double[] by = this.stand(road, 10.0, 14.0);
                this.look(by[0], by[1], by[2], road[0], road[1], road[2]);
                this.ctx.waitTicks(30);
                this.ctx.takeScreenshot("war_crater");
                this.cmd("time set 18000");
            }

            this.cmd("time add 9000");
            this.draw(false);
            for (int i = 0; i < 90 && this.scars() > 0; i++) {
                this.ctx.waitTicks(10);
            }
            this.draw(true);

            this.check(k.title + ": починили", this.scars() == 0);
            int left = diff(was, this.snap(road, 25), road, 25, k.title + " после ремонта");
            this.check(k.title + ": всё как было (" + left + ")", left <= 3);
        }

        // станция: свет гаснет и возвращается
        this.cmd("time set 15000");
        this.on(p -> {
            BankService.now(p.level().getServer());
            return 0;
        });
        this.look(hub[0] - 26, hub[1] + 14, hub[2] - 26, hub[0], hub[1], hub[2]);
        this.rest(260);
        int[] lit = this.on(p -> GridService.debugLamps(p.level()));
        this.check("ночью фонари горят (" + lit[1] + " из " + lit[0] + ")", lit[1] > 0);
        int[] st = this.on(p -> WarService.debugTarget(p.level().getServer(), Scar.STATION));
        LOG.info("DKM-WAR: станция {}", java.util.Arrays.toString(st));
        this.look(st[0] - 34, st[1] + 16, st[2] - 30, st[0], st[1], st[2]);
        this.rest(260);
        BlockState[] sw = this.snap(st, 25);
        this.strike(Kind.BALLISTIC, Scar.STATION, st, st[0] - 34, st[1] + 16, st[2] - 30, "station");
        this.ctx.waitTicks(80);
        lit = this.on(p -> GridService.debugLamps(p.level()));
        this.check("после удара по станции темно (" + lit[1] + " из " + lit[0] + ")", lit[1] == 0);
        diff(sw, this.snap(st, 25), st, 25, "станция разбита");
        this.cmd("time add 17000");
        this.draw(false);
        for (int i = 0; i < 160 && this.scars() > 0; i++) {
            this.ctx.waitTicks(10);
        }
        this.draw(true);

        int left = diff(sw, this.snap(st, 25), st, 25, "станция после ремонта");
        this.check("станцию починили (" + left + ")", this.scars() == 0 && left <= 3);
        this.check("станция даёт свет", this.on(p -> GridService.on(p.level().getServer())));

        // вход в метро
        int[] m = this.on(p -> WarService.debugTarget(p.level().getServer(), Scar.METRO));
        if (m != null) {
            this.cmd("time set 2000");
            this.look(m[0] - 20, m[1] + 9, m[2] - 16, m[0], m[1], m[2]);
            this.rest(240);
            double[] me = this.stand(m, 16.0, 26.0);
            this.look(me[0], me[1], me[2], m[0], m[1], m[2]);
            this.ctx.waitTicks(40);
            BlockState[] mw = this.snap(m, 25);
            // водопад со скалы дотекает сам, когда сюда впервые приходят: ждём, пока вода встанет
            for (int i = 0; i < 12; i++) {
                this.rest(100);
                BlockState[] next = this.snap(m, 25);
                int flow = diff(mw, next, m, 25, "метро без ударов, прошло " + (i + 1) * 100 + " тиков");
                mw = next;
                if (flow == 0 && i > 1) {
                    break;
                }
            }

            this.strike(Kind.CRUISE, Scar.METRO, m, me[0], me[1], me[2], "metro");
            this.cmd("time add 9500");
            this.draw(false);
            for (int i = 0; i < 80 && this.scars() > 0; i++) {
                this.ctx.waitTicks(10);
            }
            this.draw(true);

            left = diff(mw, this.snap(m, 25), m, 25, "метро после ремонта");
            this.check("вход в метро починили (" + left + ")", this.scars() == 0 && left <= 3);
        }
    }

    // ------------------------------------------------------------------ политика, граница, «Игла»

    private void politics() {
        this.cmd("gamemode creative @p");
        // прошлая часть могла оставить войну: снимок границы — только в мирное время
        this.cmd("dkwar stop");
        this.cmd("time set 2000");
        double[] gate = this.on(p -> {
            RailLine l = RailService.line();
            double b = RailRoad.barrierS(l.route);
            double[] c = RailRoad.point(l.route, b, 0.0);
            RailService.debugBuildAround(p.level().getServer(), (int)c[0], (int)c[2], 7);
            double[] e = RailRoad.point(l.route, b - 40.0, -7.0);
            return new double[]{c[0], c[1], c[2], e[0], e[1], e[2]};
        });
        int[] g = new int[]{(int)gate[0], (int)gate[1], (int)gate[2]};
        this.cmd("gamemode spectator @p");
        this.look(gate[3], gate[4] + 13, gate[5], gate[0], gate[1], gate[2]);
        this.rest(260);
        this.ctx.takeScreenshot("war_border_peace");
        BlockState[] was = this.snap(g, 40);
        this.cmd("dkwar quarrel foreign");
        this.cmd("gamemode creative @p");
        this.on(p -> {
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            return 0;
        });
        this.rest(160);
        this.ctx.takeScreenshot("war_border_camp");
        this.check("напряжение: лагерь построен", this.on(p -> WarData.get(p.level().getServer()).scars.stream().anyMatch(s -> s.kind == Scar.CAMP)));
        int men = this.on(p -> p.level().getEntitiesOfClass(OfficerEntity.class, p.getBoundingBox().inflate(100.0), o -> o.role() == OfficerEntity.SOLDIER || o.role() == OfficerEntity.FILTER).size());
        this.check("солдаты на местах: " + men, men >= 8);
        double[] near = this.on(p -> {
            RailLine l = RailService.line();
            double b = RailRoad.barrierS(l.route);
            double[] a = RailRoad.point(l.route, b - 36.0, -2.0);
            double[] c = RailRoad.point(l.route, b - 16.0, 4.0);
            double[] o = RailRoad.point(l.route, b - 7.0, -3.0);
            double[] e = RailRoad.point(l.route, b - 7.0, -5.5);
            return new double[]{a[0], a[1] + 2.5, a[2], c[0], c[1] + 1, c[2], o[0], o[1], o[2], e[0], e[1] + 1.4, e[2]};
        });
        this.look(near[0], near[1], near[2], near[3], near[4], near[5]);
        this.ctx.waitTicks(40);
        this.ctx.takeScreenshot("war_border_near");
        this.cmd("dkwar ultimatum foreign");
        this.ctx.waitTicks(30);
        this.check("ультиматум: граница закрыта", this.on(p -> WarService.closed(p.level().getServer())));
        this.cmd("dkwar start foreign");
        this.ctx.waitTicks(30);
        this.on(p -> {
            WarData.get(p.level().getServer()).nextWave = BankService.now(p.level().getServer()) + 20000L;
            Wallet.earn(p, 2000, "проверка");
            return 0;
        });
        this.check("война идёт", this.on(p -> WarService.phase(p.level().getServer())) == WarData.WAR);
        this.look(near[6], near[7], near[8], near[9], near[10], near[11]);
        this.ctx.waitTicks(30);
        String no = this.on(p -> WarBorder.refuse(p, true));
        // работа за границей есть (контракт подписан в городе) — значит, пустят, но через фильтрацию
        LOG.info("DKM-WAR: шлагбаум: {}", no);
        this.check("без фильтрации не пускают", no != null && !no.contains("Туризм"));
        this.on(p -> {
            p.level().getEntitiesOfClass(OfficerEntity.class, p.getBoundingBox().inflate(8.0), o -> o.role() == OfficerEntity.FILTER).stream().findFirst().ifPresent(o -> o.interact(p, InteractionHand.MAIN_HAND));
            return 0;
        });
        this.ctx.waitTicks(15);
        this.ctx.takeScreenshot("war_filter_start");
        String after = this.on(p -> WarBorder.refuse(p, true));
        LOG.info("DKM-WAR: после контракта: {}", after);
        boolean begun = this.press("Начать");
        this.ctx.takeScreenshot("war_filter_question");
        this.check("фильтрация началась", begun);
        if (begun) {
            for (int i = 0; i < 3; i++) {
                String right = this.on(WarBorder::debugAnswer);
                this.check("ответ «" + right + "»", right != null && this.press(right));
            }

            this.check("пропуск выдан", this.on(p -> WarData.get(p.level().getServer()).passes.containsKey(p.getUUID())));
        }

        this.ctx.runOnClient(mc -> mc.setScreen(null));
        this.phone("war", 160.0F, 400.0F);

        // «Игла» по шахеду
        String bought = this.on(p -> WarService.act(p, 3, 0));
        LOG.info("DKM-WAR: {}", bought);
        this.check("«Игла» куплена", this.on(p -> p.getInventory().countItem(ModItems.IGLA)) == 1);
        int[] hub = this.on(p -> {
            RoadNet n = RoadService.ready(p.level().getServer());
            return new int[]{n.hubX, n.hubY, n.hubZ};
        });
        this.look(hub[0], hub[1] + 14, hub[2], hub[0] + 40, hub[1], hub[2]);
        this.rest(200);
        this.on(p -> {
            for (int i = 0; i < 36; i++) {
                if (p.getInventory().getItem(i).is(ModItems.IGLA)) {
                    ItemStack it = p.getInventory().getItem(i).copy();
                    p.getInventory().setItem(i, ItemStack.EMPTY);
                    p.getInventory().setItem(0, it);
                }
            }

            p.getInventory().setSelectedSlot(0);
            WarService.debugStrike(p.level(), Kind.SHAHED, Scar.YARD, hub[0] + 60, p.level().getHeight(Types.MOTION_BLOCKING, hub[0] + 60, hub[2] + 40), hub[2] + 40, "проверка");
            return 0;
        });
        int before = this.on(Wallet::have);
        boolean fired = false;
        for (int i = 0; i < 600; i++) {
            Vec3 w = this.on(p -> WarService.debugWhere(p.level().getGameTime()));
            if (w == null) {
                break;
            }

            this.look(hub[0], hub[1] + 14, hub[2], w.x, w.y, w.z);
            this.ctx.waitTicks(1);
            if (!fired && w.distanceTo(new Vec3(hub[0], hub[1], hub[2])) < 170.0) {
                String r = this.on(p -> {
                    p.getMainHandItem().use(p.level(), p, InteractionHand.MAIN_HAND);
                    return WarService.debugFlying() + "/" + p.getMainHandItem();
                });
                LOG.info("DKM-WAR: выстрел: {}", r);
                fired = true;
                this.ctx.waitTicks(6);
                this.ctx.takeScreenshot("war_igla_launch");
            }
        }

        this.ctx.takeScreenshot("war_igla_hit");
        this.check("выстрелили", fired);
        int won = this.on(Wallet::have) - before;
        LOG.info("DKM-WAR: премия {}", won);
        // настоящая волна с ПВО
        WarService.noDefence = false;
        this.cmd("time set 18000");
        this.cmd("dkwar wave");
        this.ctx.waitTicks(40);
        this.check("тревога на экране", this.ctx.computeOnClient(mc -> SkyClient.debugAlert()));
        this.ctx.takeScreenshot("war_alert_hud");
        this.check("тревога в приложении: " + this.json().get("text"), this.json().get("alert").getAsBoolean());
        this.phone("alert");
        for (int i = 0; i < 150 && this.on(p -> WarService.alert(false)); i++) {
            this.ctx.waitTicks(20);
            if (i == 6 || i == 12) {
                Vec3 w = this.on(p -> WarService.debugWhere(p.level().getGameTime()));
                if (w != null) {
                    this.look(hub[0], hub[1] + 14, hub[2], w.x, w.y, w.z);
                    this.ctx.waitTicks(2);
                    this.ctx.takeScreenshot("war_wave_" + i);
                }
            }
        }

        this.check("отбой прозвучал", !this.on(p -> WarService.alert(false)));
        this.ctx.waitTicks(10);
        this.ctx.takeScreenshot("war_clear_hud");
        WarService.noDefence = true;
        this.cmd("dkwar truce");
        this.ctx.waitTicks(20);
        this.check("перемирие: граница открыта", !this.on(p -> WarService.closed(p.level().getServer())));
        this.cmd("dkwar stop");
        this.cmd("time set 2000");
        this.cmd("gamemode spectator @p");
        this.look(gate[3], gate[4] + 13, gate[5], gate[0], gate[1], gate[2]);
        this.rest(260);
        this.ctx.takeScreenshot("war_border_after");
        int left = diff(was, this.snap(g, 40), g, 40, "граница после войны");
        this.check("лагерь убрали без следа (" + left + ")", left <= 6);
    }

    // ------------------------------------------------------------------ Штайнбург

    private void city() {
        Vec3 mid = this.on(p -> CityLife.point(0.0, 120.0, 0.0));
        int built = this.on(p -> RailService.debugBuildAround(p.level().getServer(), (int)mid.x, (int)mid.z, 17));
        LOG.info("DKM-WAR: город построен: {}", built);
        this.look(mid.x, mid.y + 24, mid.z, mid.x + 60, mid.y, mid.z);
        this.rest(300);
        this.cmd("time set 15000");
        this.rest(120);
        this.ctx.takeScreenshot("war_city_night");
        int[] lamps = this.on(p -> GridService.debugCityLamps(p.level()));
        this.check("фонари Штайнбурга горят (" + lamps[1] + " из " + lamps[0] + ")", lamps[0] > 5 && lamps[1] == lamps[0]);
        this.on(p -> {
            WarData.get(p.level().getServer()).cityDark = BankService.now(p.level().getServer()) + 2000L;
            return 0;
        });
        this.rest(120);
        lamps = this.on(p -> GridService.debugCityLamps(p.level()));
        this.check("Штадтверке разбито — темно (" + lamps[1] + " из " + lamps[0] + ")", lamps[0] > 5 && lamps[1] == 0);
        Vec3 office = this.on(p -> com.mavmavcat.domkredit.rail.Eldaria.debugOffice(com.mavmavcat.domkredit.rail.Eldaria.POST));
        this.look(office.x, office.y, office.z, office.x + 5, office.y + 1, office.z);
        this.ctx.waitTicks(40);
        this.check("туриста в войну не пустили бы", this.on(p -> !com.mavmavcat.domkredit.rail.Eldaria.tied(p)));
        this.on(p -> {
            com.mavmavcat.domkredit.rail.Travel.debugGrant(p, 1);
            for (int i = 0; i < 12; i++) {
                BankService.give(p, new ItemStack(ModItems.TALER, 64));
            }

            LOG.info("DKM-WAR: контракт: {}", com.mavmavcat.domkredit.rail.Eldaria.sign(p, com.mavmavcat.domkredit.rail.Eldaria.POST));
            return 0;
        });
        this.check("теперь есть работа в Штайнбурге", this.on(com.mavmavcat.domkredit.rail.Eldaria::tied));
        List<int[]> list = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            int[] t = this.on(p -> WarService.debugTarget(p.level().getServer(), Scar.CITY));
            if (t != null) {
                list.add(t);
            }
        }

        for (int i = 0; i < Math.min(1, list.size()); i++) {
            int[] t = list.get(i);
            double[] eye = this.stand(t, 26.0, 36.0);
            double ex = eye[0];
            double ey = eye[1];
            double ez = eye[2];
            this.cmd("time set 3000");
            this.look(ex, ey, ez, t[0], t[1], t[2]);
            this.rest(200);
            BlockState[] was = this.snap(t, 25);
            this.strike(Kind.CRUISE, Scar.CITY, t, ex, ey, ez, "city");
            diff(was, this.snap(t, 25), t, 25, "в городе выбито");
            double[] by = this.stand(t, 15.0, 20.0);
            this.look(by[0], by[1], by[2], t[0], t[1], t[2]);
            this.ctx.waitTicks(60);
            this.ctx.takeScreenshot("war_city_hole");
            this.cmd("time add 15000");
            for (int q = 0; q < 140 && this.scars() > 0; q++) {
                this.ctx.waitTicks(10);
            }

            int left = diff(was, this.snap(t, 25), t, 25, "город после ремонта");
            this.check("дом в Штайнбурге восстановлен (" + left + ")", this.scars() == 0 && left <= 4);
        }
    }
}

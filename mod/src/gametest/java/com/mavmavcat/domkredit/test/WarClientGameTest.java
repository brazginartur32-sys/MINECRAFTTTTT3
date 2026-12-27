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

            WarService.testing = true;
            WarService.noDefence = true;
            this.home();
            this.city();
            this.politics();
        } finally {
            WarService.testing = false;
            WarService.noDefence = false;
        }

        LOG.info("DKM-WAR: ОШИБОК: {}", this.failures);
    }

    // ------------------------------------------------------------------ дома

    private void home() {
        int[] hub = this.on(p -> {
            RoadNet n = RoadService.ready(p.level().getServer());
            return new int[]{n.hubX, n.hubY, n.hubZ};
        });
        this.cmd("gamemode spectator @p");
        this.look(hub[0], hub[1] + 14, hub[2], hub[0] + 40, hub[1], hub[2]);
        this.ctx.waitTicks(300);
        int[] road = this.on(p -> WarService.debugTarget(p.level().getServer(), Scar.ROAD));
        LOG.info("DKM-WAR: дорога {}", java.util.Arrays.toString(road));
        // смотрим с высоты в стороне
        double[] eye = this.stand(road, 20.0, 34.0);
        double ex = eye[0];
        double ey = eye[1];
        double ez = eye[2];
        this.look(ex, ey, ez, road[0], road[1], road[2]);
        this.ctx.waitTicks(200);
        BlockState[] was = this.snap(road, 12);
        Kind[] kinds = new Kind[]{Kind.SHAHED, Kind.JET, Kind.CRUISE, Kind.GLIDE, Kind.BALLISTIC};
        for (Kind k : kinds) {
            boolean night = k == Kind.SHAHED;
            this.cmd("time set " + (night ? 18000 : 2000));
            this.strike(k, Scar.ROAD, road, ex, ey, ez, k.name().toLowerCase(Locale.ROOT));
            this.check(k.title + ": воронка появилась", this.scars() == 1);
            BlockState[] hole = this.snap(road, 12);
            int broken = diff(was, hole, road, 12, k.title + " выбил");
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

            this.cmd("time add 6000");
            for (int i = 0; i < 60 && this.scars() > 0; i++) {
                this.ctx.waitTicks(10);
            }

            this.check(k.title + ": починили", this.scars() == 0);
            int left = diff(was, this.snap(road, 12), road, 12, k.title + " после ремонта");
            this.check(k.title + ": всё как было (" + left + ")", left <= 3);
        }

        // станция: свет гаснет и возвращается
        this.cmd("time set 15000");
        this.on(p -> {
            BankService.now(p.level().getServer());
            return 0;
        });
        this.look(hub[0] - 26, hub[1] + 14, hub[2] - 26, hub[0], hub[1], hub[2]);
        this.ctx.waitTicks(260);
        int[] lit = this.on(p -> GridService.debugLamps(p.level()));
        this.check("ночью фонари горят (" + lit[1] + " из " + lit[0] + ")", lit[1] > 0);
        int[] st = this.on(p -> WarService.debugTarget(p.level().getServer(), Scar.STATION));
        LOG.info("DKM-WAR: станция {}", java.util.Arrays.toString(st));
        this.look(st[0] - 34, st[1] + 16, st[2] - 30, st[0], st[1], st[2]);
        this.ctx.waitTicks(260);
        BlockState[] sw = this.snap(st, 13);
        this.strike(Kind.BALLISTIC, Scar.STATION, st, st[0] - 34, st[1] + 16, st[2] - 30, "station");
        this.ctx.waitTicks(80);
        lit = this.on(p -> GridService.debugLamps(p.level()));
        this.check("после удара по станции темно (" + lit[1] + " из " + lit[0] + ")", lit[1] == 0);
        diff(sw, this.snap(st, 13), st, 13, "станция разбита");
        this.cmd("time add 15000");
        for (int i = 0; i < 80 && this.scars() > 0; i++) {
            this.ctx.waitTicks(10);
        }

        int left = diff(sw, this.snap(st, 13), st, 13, "станция после ремонта");
        this.check("станцию починили (" + left + ")", this.scars() == 0 && left <= 3);
        this.check("станция даёт свет", this.on(p -> GridService.on(p.level().getServer())));

        // вход в метро
        int[] m = this.on(p -> WarService.debugTarget(p.level().getServer(), Scar.METRO));
        if (m != null) {
            this.cmd("time set 2000");
            this.look(m[0] - 20, m[1] + 9, m[2] - 16, m[0], m[1], m[2]);
            this.ctx.waitTicks(240);
            double[] me = this.stand(m, 16.0, 26.0);
            this.look(me[0], me[1], me[2], m[0], m[1], m[2]);
            this.ctx.waitTicks(40);
            BlockState[] mw = this.snap(m, 12);
            // водопад со скалы дотекает сам, когда сюда впервые приходят: ждём, пока вода встанет
            for (int i = 0; i < 12; i++) {
                this.ctx.waitTicks(100);
                BlockState[] next = this.snap(m, 12);
                int flow = diff(mw, next, m, 12, "метро без ударов, прошло " + (i + 1) * 100 + " тиков");
                mw = next;
                if (flow == 0 && i > 1) {
                    break;
                }
            }

            this.strike(Kind.CRUISE, Scar.METRO, m, me[0], me[1], me[2], "metro");
            this.cmd("time add 7000");
            for (int i = 0; i < 80 && this.scars() > 0; i++) {
                this.ctx.waitTicks(10);
            }

            left = diff(mw, this.snap(m, 12), m, 12, "метро после ремонта");
            this.check("вход в метро починили (" + left + ")", this.scars() == 0 && left <= 3);
        }
    }

    // ------------------------------------------------------------------ политика, граница, «Игла»

    private void politics() {
        this.cmd("gamemode creative @p");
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
        this.ctx.waitTicks(260);
        this.ctx.takeScreenshot("war_border_peace");
        BlockState[] was = this.snap(g, 40);
        this.cmd("dkwar quarrel foreign");
        this.cmd("gamemode creative @p");
        this.on(p -> {
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            return 0;
        });
        this.ctx.waitTicks(160);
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
        this.ctx.waitTicks(200);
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
        this.ctx.waitTicks(260);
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
        this.ctx.waitTicks(300);
        this.cmd("time set 15000");
        this.ctx.waitTicks(120);
        this.ctx.takeScreenshot("war_city_night");
        int[] lamps = this.on(p -> GridService.debugCityLamps(p.level()));
        this.check("фонари Штайнбурга горят (" + lamps[1] + " из " + lamps[0] + ")", lamps[0] > 5 && lamps[1] == lamps[0]);
        this.on(p -> {
            WarData.get(p.level().getServer()).cityDark = BankService.now(p.level().getServer()) + 2000L;
            return 0;
        });
        this.ctx.waitTicks(120);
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
            this.ctx.waitTicks(200);
            BlockState[] was = this.snap(t, 13);
            this.strike(Kind.CRUISE, Scar.CITY, t, ex, ey, ez, "city");
            diff(was, this.snap(t, 13), t, 13, "в городе выбито");
            double[] by = this.stand(t, 15.0, 20.0);
            this.look(by[0], by[1], by[2], t[0], t[1], t[2]);
            this.ctx.waitTicks(60);
            this.ctx.takeScreenshot("war_city_hole");
            this.cmd("time add 9000");
            for (int q = 0; q < 90 && this.scars() > 0; q++) {
                this.ctx.waitTicks(10);
            }

            int left = diff(was, this.snap(t, 13), t, 13, "город после ремонта");
            this.check("дом в Штайнбурге восстановлен (" + left + ")", this.scars() == 0 && left <= 4);
        }
    }
}

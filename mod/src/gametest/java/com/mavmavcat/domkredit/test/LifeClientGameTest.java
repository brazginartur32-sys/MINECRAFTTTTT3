package com.mavmavcat.domkredit.test;

import com.mavmavcat.domkredit.client.MenuScreen;
import com.mavmavcat.domkredit.law.Breakout;
import com.mavmavcat.domkredit.law.Campus;
import com.mavmavcat.domkredit.law.CampusPlan;
import com.mavmavcat.domkredit.law.Colony;
import com.mavmavcat.domkredit.law.Custody;
import com.mavmavcat.domkredit.law.LawData;
import com.mavmavcat.domkredit.law.Life;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.components.Button;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Жизнь колонии: каждый случай, война и побеги — от начала до конца (включается -Ddkm.lifeTest=life|war|run). */
public class LifeClientGameTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("DKM-LIFE");
    private static final Map<String, Integer> TIME = Map.ofEntries(
        Map.entry("байка", 13000), Map.entry("станок", 4000), Map.entry("храп", 16300), Map.entry("шмон", 16300), Map.entry("тёмная", 16300), Map.entry("бунт", 6200), Map.entry("прогул", 4000)
    );
    private int failures;
    private TestSingleplayerContext sp;
    private ClientGameTestContext ctx;
    private int shot;
    private int deaths;
    private int pick;

    private void check(String what, boolean ok) {
        if (ok) {
            LOG.info("DKM-LIFE OK: {}", what);
        } else {
            this.failures++;
            LOG.error("DKM-LIFE FAIL: {}", what);
        }
    }

    private <T> T on(Function<ServerPlayer, T> f) {
        return this.sp.getServer().computeOnServer((MinecraftServer s) -> f.apply(s.getPlayerList().getPlayers().get(0)));
    }

    private LawData.Record rec(ServerPlayer p) {
        return LawData.get(p.level().getServer()).record(p.getUUID());
    }

    private void snap(String name) {
        String file = String.format(Locale.ROOT, "life_%03d", this.shot++);
        this.ctx.takeScreenshot(TestScreenshotOptions.of(file).withSize(640, 360));
        LOG.info("DKM-LIFE снимок {} {}", file, name);
    }

    private void camera(CameraType c) {
        this.ctx.runOnClient(mc -> mc.options.setCameraType(c));
    }

    private void go(double u, double y, double t, float yaw) {
        this.on(p -> {
            Vec3 v = Campus.debugAt(p.level().getServer(), u, y, t);
            p.teleportTo(p.level(), v.x, v.y, v.z, java.util.Set.of(), yaw, 0.0F, true);
            return 0;
        });
        this.ctx.waitTicks(6);
    }

    private void time(int t) {
        this.sp.getServer().runOnServer(s -> {
            long d = s.overworld().getDayTime();
            long to = d - Math.floorMod(d, 24000L) + t;
            s.overworld().setDayTime(to < d ? to + 24000L : to);
        });
        this.ctx.waitTicks(24);
    }

    /** Нажать вариант: по характеру игрока; у «последнего» — самый дерзкий. */
    private String choose() {
        int n = this.pick;
        return this.ctx.computeOnClient(mc -> {
            if (!(mc.screen instanceof MenuScreen s)) {
                return "";
            }

            List<Button> l = new ArrayList<>();
            for (var w : s.children()) {
                if (w instanceof Button b && b.active) {
                    l.add(b);
                }
            }

            if (l.isEmpty()) {
                return "";
            }

            Button b = l.get(n >= 9 ? Math.max(0, l.size() - 2) : Math.min(n, Math.max(0, l.size() - 2)));
            String text = b.getMessage().getString();
            b.onPress(null);
            return text;
        });
    }

    private String state() {
        return this.on(p -> Life.debug(p) + " | " + Custody.debugStep(p) + " | " + Breakout.debug(p));
    }

    private static String step(String s) {
        int i = s.indexOf(" уважение");
        return (i < 0 ? s : s.substring(0, i)).replaceAll("[0-9]+", "#");
    }

    /** Прогружен ли мир вокруг игрока у сервера и у клиента; пусто — всё в порядке. */
    private String world() {
        String server = this.on(p -> {
            var src = p.level().getChunkSource();
            var c = p.chunkPosition();
            int have = 0;
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    have += src.getChunkNow(c.x + dx, c.z + dz) != null ? 1 : 0;
                }
            }

            String sender = "";
            try {
                for (var q : p.connection.chunkSender.getClass().getDeclaredFields()) {
                    if (!java.lang.reflect.Modifier.isStatic(q.getModifiers())) {
                        q.setAccessible(true);
                        Object v = q.get(p.connection.chunkSender);
                        sender += " " + q.getName() + "=" + (v instanceof java.util.Collection<?> l ? l.size() : v);
                    }
                }
            } catch (ReflectiveOperationException x) {
                sender = " " + x;
            }

            return have + " из 49;" + sender + "; ждут генерации " + src.getPendingTasksCount() + ", загружено " + src.getLoadedChunksCount();
        });
        int client = this.ctx.computeOnClient(mc -> {
            int have = 0;
            var c = mc.player.chunkPosition();
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    have += mc.level.getChunkSource().hasChunk(c.x + dx, c.z + dz) ? 1 : 0;
                }
            }

            return have;
        });
        return server.startsWith("49 ") && client == 49 ? "" : "сервер " + server + "; клиент " + client + " из 49";
    }

    /** Довести случай до конца, снимая каждый новый шаг. */
    private void live(String id, int limit, java.util.function.BooleanSupplier done) {
        String was = "";
        int since = 0;
        int still = 0;
        boolean shift = false;
        for (int i = 0; i < limit; i += 4) {
            this.ctx.waitTicks(4);
            since += 4;
            String now = this.state();
            String st = step(now);
            boolean menu = this.ctx.computeOnClient(mc -> mc.screen instanceof MenuScreen);
            if (!st.equals(was) && since >= 12 || since >= 60 || menu) {
                if (!st.equals(was)) {
                    still = 0;
                } else {
                    still += since;
                }

                was = st;
                since = 0;
                LOG.info("DKM-LIFE {} +{}: {}", id, i, now);
                String world = this.world();
                if (!world.isEmpty()) {
                    LOG.info("DKM-LIFE {} мир не прогружен: {}", id, world);
                }

                this.snap(id + " " + st);
            }

            if (menu) {
                String b = this.choose();
                LOG.info("DKM-LIFE {} выбор: {}", id, b);
                this.ctx.waitTicks(4);
            }

            // человек: приседает, прыгает и бьёт
            if (i % 12 == 0) {
                shift = !shift;
                if (shift) {
                    this.ctx.getInput().holdKey(o -> o.keyShift);
                } else {
                    this.ctx.getInput().releaseKey(o -> o.keyShift);
                }
            }

            if (i % 20 == 0 && i > 40) {
                this.on(p -> {
                    Life.debugFollow(p);
                    return 0;
                });
            }

            // мини-игры: частые нажатия прыжка
            if (List.of("армрестлинг", "концерт", "картошка").contains(id)) {
                if (i % 8 == 0) {
                    this.ctx.getInput().holdKey(o -> o.keyJump);
                } else {
                    this.ctx.getInput().releaseKey(o -> o.keyJump);
                }
            } else if (this.pick % 2 == 1 && i % 8 == 0) {
                this.on(p -> {
                    Life.debugPunch(p);
                    return 0;
                });
            }

            if (done.getAsBoolean()) {
                this.ctx.getInput().releaseKey(o -> o.keyShift);
                this.ctx.getInput().releaseKey(o -> o.keyJump);
                this.check(id + " — закончилось за " + i + " тиков; " + now, true);
                return;
            }
        }

        this.ctx.getInput().releaseKey(o -> o.keyShift);
        this.check(id + " — не закончилось за " + limit + ": " + this.state(), false);
        this.snap(id + "_stuck");
    }

    private void calm() {
        if (this.on(p -> p.isDeadOrDying())) {
            this.check("жив перед следующей проверкой", false);
            this.ctx.runOnClient(mc -> {
                mc.player.respawn();
                mc.setScreen(null);
            });
            this.ctx.waitTicks(40);
        }

        this.on(p -> {
            LawData.Record r = this.rec(p);
            if (r.stage != LawData.Record.COLONY) {
                Colony.debugAdmit(p, 60);
            }

            r.shizo = 0L;
            r.bads = 0;
            r.termLeft = r.termAll = 480000L;
            r.rep = 0;
            Life.debugRest(p, 9999);
            p.setHealth(p.getMaxHealth());
            p.getFoodData().setFoodLevel(20);
            return 0;
        });
    }


    private void after(String id) {
        String bad = this.on(p -> {
            Vec3 a = Campus.debugAt(p.level().getServer(), 0, 0, 0);
            double u = p.getX() - a.x;
            double t = p.getZ() - a.z;
            StringBuilder b = new StringBuilder();
            if (p.isPassenger()) {
                b.append("остался сидеть; ");
            }

            // война и драки убивать не должны: смерть здесь — всегда чья-то ошибка
            int died = p.getStats().getValue(net.minecraft.stats.Stats.CUSTOM.get(net.minecraft.stats.Stats.DEATHS));
            if (died > this.deaths) {
                this.deaths = died;
                b.append("умер; ");
            }

            if (p.getHealth() < 7.0F) {
                b.append("здоровья ").append(Math.round(p.getHealth())).append("; ");
            }

            if (p.isInvisible()) {
                b.append("невидим; ");
            }

            if (p.isInWall()) {
                b.append("в стене; ");
            }

            if (!p.isPassenger() && !p.isSleeping() && !p.level().noCollision(p, p.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(p.position()).deflate(0.06))) {
                b.append("не может встать; ");
            }

            if (this.rec(p).stage == LawData.Record.COLONY && (u < 38 || u > 98 || t < 12 || t > 63 || p.getY() < a.y - 6 || p.getY() > a.y + 7)) {
                b.append("вне колонии; ");
            }

            for (String w : com.mavmavcat.domkredit.law.Watch.bad()) {
                b.append(w).append("; ");
            }

            int lost = 0;
            for (var o : p.level().getEntitiesOfClass(com.mavmavcat.domkredit.entity.OfficerEntity.class, p.getBoundingBox().inflate(90.0))) {
                if (o.isInWall()) {
                    lost++;
                    b.append(o.getName().getString()).append(" в стене ").append(o.blockPosition().subtract(net.minecraft.core.BlockPos.containing(a)).toShortString()).append("; ");
                }
            }

            return b.toString();
        });
        this.check(id + " потом: " + (bad.isEmpty() ? "всё на местах" : bad) + this.on(p -> " | взысканий " + this.rec(p).bads + ", ШИЗО " + this.rec(p).shizo + ", уважение " + this.rec(p).rep), bad.isEmpty());
    }

    private double[] spot(String id) {
        return switch (id) {
            case "пенальти" -> new double[]{70, 1, 52, 0};
            case "байка", "храп", "шмон", "тёмная" -> new double[]{50.5, 1, 38.5, 180};
            case "концерт" -> new double[]{56.5, 1, 23.5, 0};
            case "станок" -> new double[]{89.5, 1, 24, 180};
            case "бунт" -> new double[]{69.5, 1, 41.5, 0};
            default -> new double[]{66.5, 1, 29.5, 0};
        };
    }

    @Override
    public void runTest(ClientGameTestContext ctx) {
        String mode = System.getProperty("dkm.lifeTest");
        if (mode == null) {
            return;
        }

        com.mavmavcat.domkredit.law.Watch.start();

        this.ctx = ctx;
        this.pick = Integer.getInteger("dkm.pick", 0);
        String only = System.getProperty("dkm.only", "");
        ctx.runOnClient(mc -> {
            mc.options.renderDistance().set(5);
            mc.options.simulationDistance().set(5);
        });
        ctx.getInput().resizeWindow(256, 144);
        if (!mode.contains("run")) {
            com.mavmavcat.domkredit.Safe.off = java.util.Set.of("RoadService", "MetroService", "RailService", "GridService", "Eldaria", "PoliceHouse");
        }

        List<String> plan = CampusPlan.check();
        this.check("чертёж суда и колонии: " + plan, plan.isEmpty());
        try (TestSingleplayerContext world = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("777")).create()) {
            this.sp = world;
            ctx.waitTicks(40);
            world.getServer().runCommand("gamerule advance_time false");
            world.getServer().runCommand("gamerule spawn_mobs false");
            world.getServer().runCommand("time set 13000");
            world.getServer().runCommand("gamemode spectator @p");
            world.getServer().runOnServer(s -> Campus.debugPlace(s, 2837, 71, 31));
            boolean ok = false;
            for (int i = 0; i < 400 && !ok; i++) {
                ctx.waitTicks(20);
                ok = world.getServer().computeOnServer(Campus::ready);
            }

            this.check("колония построена", ok);
            this.go(50.5, 1, 38.5, 0);
            world.getServer().runCommand("gamemode survival @p");
            this.on(p -> {
                Colony.debugAdmit(p, 60);
                Life.debugRest(p, 9999);
                return 0;
            });
            ctx.waitTicks(80);
            LOG.info("DKM-LIFE {}", this.on(Colony::debug));
            if (mode.contains("life")) {
                this.life(only.isEmpty() ? null : Arrays.asList(only.split(",")));
            }

            if (mode.contains("sutki")) {
                this.wartime();
            }

            if (mode.contains("beds")) {
                this.beds();
            }

            if (mode.contains("plan")) {
                this.plan();
            }

            if (mode.contains("war")) {
                this.war(only);
            }

            if (mode.contains("hunt")) {
                this.hunt();
            }

            if (mode.contains("run")) {
                this.run(only.isEmpty() ? null : Arrays.asList(only.split(",")));
            }
        }

        LOG.info("DKM-LIFE: ОШИБОК: {}", this.failures);
    }

    private void life(List<String> only) {
        List<String> all = new ArrayList<>(List.of("привет", "прогул", "запретка", "шизо", "картошка"));
        all.addAll(1, this.on(p -> Life.debugKinds()));
        for (String id : all) {
            // по названию или по номеру: русские буквы до игры доходят не всегда
            if (only != null && !only.contains(id) && !only.contains("" + all.indexOf(id))) {
                continue;
            }

            this.camera(this.shot % 2 == 0 ? CameraType.THIRD_PERSON_BACK : CameraType.THIRD_PERSON_FRONT);
            this.calm();
            this.time(TIME.getOrDefault(id, 13000));
            this.calm();
            double[] q = this.spot(id);
            this.go(q[0], q[1], q[2], (float)q[3]);
            this.ctx.waitTicks(70);
            boolean ok = this.on(p -> {
                LawData.Record r = this.rec(p);
                r.goods = 2;
                r.account = 40;
                r.snitch = id.equals("донос") || id.equals("тёмная") ? 2 : 0;
                r.past = id.equals("привет") ? 0 : 1;
                return Life.debugStart(p, id);
            });
            this.check("случай «" + id + "» начался", ok);
            if (ok) {
                this.live(id, 3600, () -> this.on(p -> Life.debugIdle(p)));
                this.ctx.waitTicks(10);
                this.after(id);
            }
        }
    }

    /** Ночь: все на койках, никто не ужинает, двойников нет — и после ухода столовой из видимости тоже. */
    private void beds() {
        this.camera(CameraType.FIRST_PERSON);
        this.calm();
        this.time(11200);
        this.go(69.5, 1, 41.5, -60);
        this.ctx.waitTicks(500);
        this.snap("ужин");
        // телефон с малой дальностью: столовая пропадает из мира, люди в ней — тоже
        this.ctx.runOnClient(mc -> {
            mc.options.renderDistance().set(2);
            mc.options.simulationDistance().set(5);
        });
        for (int i = 0; i < 3; i++) {
            this.go(40.5, 1, 14.5, 0);
            this.ctx.waitTicks(160);
            LOG.info("DKM-LIFE вдали: {}", this.on(Colony::debug) + " | " + this.on(Colony::debugNight));
            this.go(69.5, 1, 41.5, -60);
            this.ctx.waitTicks(60);
        }

        this.snap("вернулся");
        String twins = this.on(Colony::debugNight);
        this.check("двойников нет: " + twins, !twins.contains("двойник"));
        this.ctx.runOnClient(mc -> mc.options.renderDistance().set(5));
        this.time(16300);
        this.go(50.5, 1, 38.5, 90);
        this.ctx.waitTicks(900);
        this.snap("ночь запад");
        this.go(50.5, 1, 42.5, -90);
        this.ctx.waitTicks(20);
        this.snap("ночь восток");
        this.go(45.5, 1, 39.5, 90);
        this.ctx.waitTicks(20);
        this.snap("койка вблизи");
        String night = this.on(Colony::debugNight);
        this.check("ночью все на койках: " + night, night.isEmpty());
        // толкнули спящего
        this.go(42.9, 1.7, 38.5, 0);
        this.ctx.waitTicks(60);
        night = this.on(Colony::debugNight);
        this.check("спящего не столкнуть: " + night, night.isEmpty());
        this.time(3000);
        this.ctx.waitTicks(900);
        String day = this.on(Colony::debugNight);
        this.check("днём встали, двойников нет: " + day, day.isEmpty());
    }

    /** Обычные сутки на войне, без сирены: проверка внизу, ночёвка в подвале, лаз наверху, подъём. */
    private void wartime() {
        this.camera(CameraType.FIRST_PERSON);
        this.calm();
        this.on(p -> {
            Life.debugWartime(true);
            return 0;
        });
        this.time(3000);
        this.calm();
        this.go(50.5, 1, 40.5, 0);
        this.time(10050);
        this.ctx.waitTicks(20);
        this.snap("проверка на войне");
        this.ctx.waitTicks(160);
        this.snap("стрелка вниз");
        LOG.info("DKM-LIFE сутки войны: {}", this.on(Colony::debug));
        this.go(47.5, -5, 42.5, 0);
        this.ctx.waitTicks(400);
        this.snap("строй в подвале");
        this.go(47.5, -5, 40.5, 0);
        this.live("проверка на войне", 1600, () -> this.on(p -> (this.rec(p).marks & 2) != 0 && Life.debugIdle(p)));
        // номера тут называют наугад: трижды мимо — одно честное взыскание, больше быть не должно
        this.check("после проверки взысканий " + this.on(p -> this.rec(p).bads), this.on(p -> this.rec(p).bads <= 1));
        this.on(p -> {
            com.mavmavcat.domkredit.law.Plan.debugPlan(p, 1);
            this.rec(p).spoon = true;
            this.rec(p).dug = 0;
            this.rec(p).doll = true;
            return 0;
        });
        this.time(16300);
        this.calm();
        this.go(52.5, -5, 40.5, 90);
        this.ctx.waitTicks(1200);
        this.calm();
        this.snap("подвал ночью");
        String night = this.on(Colony::debugNight);
        this.check("в подвале все на койках: " + night, night.isEmpty());
        double low = this.on(p -> Campus.debugAt(p.level().getServer(), 0, 0, 0).y) - 0.6;
        String up = this.on(p -> Colony.debugAbove(p, low));
        this.check("наверху никто не спит: " + up, up.isEmpty());
        this.go(52.5, 1, 40.5, 90);
        this.ctx.waitTicks(900);
        this.snap("наверху ночью");
        this.check("наверху с ложкой за прогул не считают: взысканий " + this.on(p -> this.rec(p).bads), this.on(p -> this.rec(p).bads == 0 && this.rec(p).shizo == 0L));
        this.go(43.5, 1, 37.5, 90);
        for (int i = 0; i < 6; i++) {
            for (int k = 0; k < 60 && this.on(Colony::debugGuard); k++) {
                this.ctx.waitTicks(20);
            }

            this.tap(41, 1, 37);
            this.ctx.waitTicks(10);
        }

        this.snap("ковыряет на войне");
        this.check("на войне лаз ковыряется: " + this.on(p -> this.rec(p).dug) + " %, ложка " + this.on(p -> this.rec(p).spoon), this.on(p -> this.rec(p).dug >= 16 && this.rec(p).spoon));
        this.on(p -> {
            this.rec(p).spoon = false;
            this.rec(p).plan = 0;
            return 0;
        });
        this.go(45.5, -5, 39.5, 90);
        this.time(23990);
        this.ctx.waitTicks(500);
        String day = this.on(Colony::debugNight);
        this.snap("подъём на войне");
        this.check("утром встали, двойников нет: " + day, day.isEmpty());
        this.on(p -> {
            Life.debugWartime(false);
            return 0;
        });
        this.after("сутки войны");
    }

    private boolean choose(String text) {
        boolean ok = this.ctx.computeOnClient(mc -> {
            if (mc.screen instanceof MenuScreen m) {
                for (var w : m.children()) {
                    if (w instanceof net.minecraft.client.gui.components.Button q && q.active && q.getMessage().getString().contains(text)) {
                        q.onPress(null);
                        return true;
                    }
                }
            }

            return false;
        });
        this.check("нажали «" + text + "»", ok);
        this.ctx.waitTicks(12);
        return ok;
    }

    private void tap(int u, int y, int t) {
        this.on(p -> {
            LawData d = LawData.get(p.level().getServer());
            net.minecraft.core.BlockPos at = new net.minecraft.core.BlockPos(d.cx + u, d.cy + y, d.cz + t);
            com.mavmavcat.domkredit.law.LawService.onUseBlock(p, p.level(), net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(at), net.minecraft.core.Direction.UP, at, false));
            return 0;
        });
        this.ctx.waitTicks(6);
    }

    /** План побега: окно у койки, простыни, кукла, форма из прачечной — и ремонт колонии из прошлой версии. */
    private void plan() {
        this.camera(CameraType.FIRST_PERSON);
        this.calm();
        this.time(13000);
        this.calm();
        this.on(p -> {
            Campus.debugOld(p.level().getServer());
            return 0;
        });
        this.until("колонию перестроили", 2400, () -> this.on(p -> Campus.debugFresh(p.level().getServer())));
        this.debts();
        int[] shelf = {90, 1, 55};
        int[] peg = {84, 2, 54};
        this.go(43.5, 1, 37.5, 90);
        this.tap(43, 1, 36);
        this.snap("койка");
        LOG.info("DKM-LIFE {}", this.<String>on(com.mavmavcat.domkredit.law.Plan::debug));
        for (String s : List.of("лаз", "верёв", "форм", "фургон")) {
            if (this.choose(s)) {
                this.snap("план " + s);
                LOG.info("DKM-LIFE {}", this.<String>on(com.mavmavcat.domkredit.law.Plan::debug));
                this.choose("Передумать");
            }
        }

        this.ctx.runOnClient(mc -> mc.setScreen(null));
        this.go(88.5, 1, 54.5, -90);
        this.calm(); // после обыска на входе передышка снова короткая
        for (int i = 0; i < 6; i++) {
            this.tap(shelf[0], shelf[1], shelf[2]);
            this.ctx.waitTicks(64);
        }

        this.snap("бельё");
        this.check("простыней набрали: " + this.on(p -> this.rec(p).rope), this.on(p -> this.rec(p).rope) == 5);
        this.go(43.5, 1, 37.5, 90);
        this.tap(43, 1, 36);
        this.choose("верёв");
        if (this.choose("Сложить")) {
            this.check("кукла на койке", this.on(p -> this.rec(p).doll));
        }

        this.ctx.runOnClient(mc -> mc.setScreen(null));
        this.ctx.waitTicks(40);
        this.snap("кукла");

        // форма: три прищепки, на шаги — присесть
        for (int round = 0; round < 2; round++) {
            boolean sneak = round == 0;
            this.calm();
            this.go(86.0, 1, 54.5, 90);
            this.on(p -> {
                this.rec(p).marks &= ~16384;
                this.rec(p).bag &= ~4;
                return 0;
            });
            this.ctx.waitTicks(10);
            this.tap(peg[0], peg[1], peg[2]);
            this.camera(CameraType.THIRD_PERSON_BACK);
            for (int i = 0; i < 60 && !this.on(p -> Life.debugIdle(p)); i++) {
                String title = this.on(p -> Life.debug(p));
                this.tap(peg[0], peg[1], peg[2]);
                if (sneak) {
                    this.ctx.getInput().holdKey(o -> o.keyShift);
                }

                this.ctx.waitTicks(20);
                if (i % 5 == 1) {
                    this.snap("форма " + round);
                }

                LOG.info("DKM-LIFE форма: {}", title);
            }

            this.ctx.getInput().releaseKey(o -> o.keyShift);
            LOG.info("DKM-LIFE форма, итог: {}", this.<String>on(p -> "сумка " + this.rec(p).bag + ", взысканий " + this.rec(p).bads + ", подозрение " + this.rec(p).sus));
            this.calm();
        }

        this.after("план");
    }

    /** Пока сидит, срок кредита сдвигается вместе с часами: пеня не капает, коллектор не едет. */
    private void debts() {
        this.on(p -> {
            var bank = com.mavmavcat.domkredit.bank.BankData.get(p.level().getServer());
            var l = new com.mavmavcat.domkredit.bank.BankData.Loan();
            l.id = bank.newId();
            l.kind = "cash";
            l.title = "Проверка срока";
            l.owner = p.getUUID();
            l.ownerName = "проверка";
            l.totalDue = 100;
            l.perPayment = 25;
            l.paymentsTotal = 4;
            l.periodDays = 4;
            l.nextDue = com.mavmavcat.domkredit.bank.BankService.now(p.level().getServer()) + 300L;
            bank.loans.add(l);
            return 0;
        });
        this.ctx.waitTicks(30);
        this.time(15000);
        this.ctx.waitTicks(60);
        String now = this.on(p -> {
            var bank = com.mavmavcat.domkredit.bank.BankData.get(p.level().getServer());
            var l = bank.loans.get(bank.loans.size() - 1);
            bank.loans.remove(l);
            return "до срока " + (l.nextDue - com.mavmavcat.domkredit.bank.BankService.now(p.level().getServer())) + ", пеня " + l.penalty;
        });
        this.check("долг ждёт, пока сидит: " + now, now.endsWith("пеня 0") && !now.contains("-"));
    }

    private void war(String only) {
        String[] name = {"барак", "столовая", "цех", "стена", "штаб", "плац"};
        this.camera(CameraType.THIRD_PERSON_BACK);
        for (int i = 0; i < 6; i++) {
            if (!only.isEmpty() && !only.contains("" + i)) {
                continue;
            }

            int where = i;
            this.calm();
            this.on(p -> {
                Life.debugWar(false, where);
                Life.debugHeal(p);
                return 0;
            });
            if (i == 0) {
                // подъём и расчёт в подвале, потом ночь внизу
                this.on(p -> {
                    Life.debugWar(true, 5);
                    Life.debugWar(false, 5);
                    return 0;
                });
            }

            this.time(i % 2 == 0 ? 13000 : 16300);
            this.go(70.5, 1, 27.5, 0);
            this.ctx.waitTicks(60);
            this.on(p -> {
                Life.debugWar(true, where);
                return 0;
            });
            this.ctx.waitTicks(30);
            this.live("прилёт: " + name[i], 6000, () -> this.on(p -> Life.debugIdle(p) && !Custody.debugBusy(p) && !this.rec(p).moved));
            this.after("прилёт: " + name[i]);
            this.on(p -> {
                Life.debugWar(false, -1);
                return 0;
            });
            this.ctx.waitTicks(60);
            this.live("после: " + name[i], 1200, () -> this.on(p -> Life.debugIdle(p) && !Custody.debugBusy(p) && !this.rec(p).moved));
        }
    }

    private boolean until(String what, int limit, java.util.function.BooleanSupplier done) {
        for (int i = 0; i < limit; i += 4) {
            if (done.getAsBoolean()) {
                this.check(what + " (" + i + " тиков)", true);
                this.snap(what);
                return true;
            }

            this.ctx.waitTicks(4);
            if (i % 120 == 60) {
                this.snap(what);
            }
        }

        this.check(what + " — не дождались: " + this.state(), false);
        this.snap(what);
        return false;
    }

    /** Поставить на землю в стороне от колонии или где угодно в мире. */
    private void drop(double x, double z, float yaw) {
        this.on(p -> {
            p.level().getChunk((int)Math.floor(x) >> 4, (int)Math.floor(z) >> 4);
            int y = p.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int)Math.floor(x), (int)Math.floor(z));
            p.teleportTo(p.level(), x, y, z, java.util.Set.of(), yaw, 0.0F, true);
            return 0;
        });
        this.ctx.waitTicks(10);
    }

    private long later(long ticks) {
        return this.on(p -> {
            long now = com.mavmavcat.domkredit.bank.BankService.now(p.level().getServer());
            this.rec(p).nextPatrol = now + ticks;
            return now;
        });
    }

    /** Жизнь в бегах: оторваться, попутка, переодеться, прохожий, обыск дома, явка с повинной. */
    private void hunt() {
        this.camera(CameraType.THIRD_PERSON_BACK);
        this.calm();
        this.time(1000);
        this.calm();
        // обыск на входе доигрывает в колонии: выпускать посреди него нельзя
        this.until("обыск на входе прошёл", 1200, () -> this.on(p -> Life.debugIdle(p) && this.rec(p).searched));
        this.calm();
        this.on(p -> {
            Breakout.debugOut(p, true);
            return 0;
        });
        this.until("вышли с собакой", 900, () -> this.on(p -> Breakout.debug(p).contains("людей 2")));
        for (int i = 0; i < 5 && this.on(p -> Breakout.debug(p).startsWith("погоня")); i++) {
            Vec3 a = this.on(p -> Campus.debugAt(p.level().getServer(), 34.5, 1, 5.5));
            this.drop(a.x - 90.0 + i % 2 * 180.0, a.z, 0.0F);
            this.ctx.waitTicks(90);
        }

        this.until("оторвались", 400, () -> this.on(p -> Breakout.debug(p).equals("погони нет") && this.rec(p).fugitive));
        this.later(500000L);
        this.go(30.5, 1, 5.5, 180.0F);
        this.ctx.getInput().holdKey(o -> o.keyShift);
        this.until("попутка остановилась", 400, () -> this.on(Custody::debugBusy));
        this.ctx.getInput().releaseKey(o -> o.keyShift);
        net.minecraft.core.BlockPos home = this.on(Breakout::debugHome);
        this.until("попутка довезла до дома", 900, () -> this.on(p -> !Custody.debugBusy(p) && Math.sqrt(p.blockPosition().distSqr(home)) < 20.0));
        this.later(500000L);
        this.drop(home.getX() + 0.5, home.getZ() + 0.5, 0.0F);
        this.until("переоделся", 300, () -> this.on(p -> (this.rec(p).bag & 16) == 0));

        // прохожий узнаёт робу
        this.on(p -> this.rec(p).bag |= 16);
        this.drop(home.getX() + 40.5, home.getZ() + 0.5, 0.0F);
        this.sp.getServer().runCommand("execute at @p run summon minecraft:villager ~2 ~ ~2 {NoAI:1b}");
        long now = this.later(500000L);
        this.until("прохожий позвонил", 2400, () -> this.on(p -> this.rec(p).nextPatrol < now + 100000L || p.getInventory().countItem(net.minecraft.world.item.Items.APPLE) > 0));
        this.later(500000L);

        // обыск: домик с дверью у самого дома
        this.sp.getServer().runCommand("kill @e[type=minecraft:villager]");
        this.drop(home.getX() + 0.5, home.getZ() + 0.5, 0.0F);
        this.sp.getServer().runCommand("execute at @p run fill ~-4 ~-1 ~-4 ~4 ~4 ~12 minecraft:air");
        this.sp.getServer().runCommand("execute at @p run fill ~-4 ~-1 ~-4 ~4 ~-1 ~12 minecraft:stone_bricks");
        this.sp.getServer().runCommand("execute at @p run fill ~-3 ~ ~-3 ~3 ~3 ~3 minecraft:white_concrete hollow");
        this.sp.getServer().runCommand("execute at @p run fill ~-2 ~-1 ~-2 ~2 ~-1 ~2 minecraft:oak_planks");
        this.sp.getServer().runCommand("execute at @p run fill ~-2 ~ ~-2 ~2 ~2 ~2 minecraft:air");
        this.sp.getServer().runCommand("execute at @p run setblock ~ ~ ~3 minecraft:oak_door[facing=south,half=lower]");
        this.sp.getServer().runCommand("execute at @p run setblock ~ ~1 ~3 minecraft:oak_door[facing=south,half=upper]");
        this.sp.getServer().runCommand("execute at @p run setblock ~2 ~2 ~ minecraft:lantern");
        this.ctx.waitTicks(20);
        boolean raid = this.on(Breakout::debugRaid);
        this.check("обыск дома начался", raid);
        if (raid) {
            this.live("обыск", 4000, () -> this.on(p -> !Custody.debugBusy(p) && this.rec(p).stage > 1));
        }

        // явка
        this.calm();
        // обыск на входе доигрывает в колонии: выпускать посреди него нельзя
        this.until("обыск на входе окончен", 1200, () -> this.on(p -> Life.debugIdle(p) && this.rec(p).searched));
        this.on(p -> {
            Breakout.debugOut(p, false);
            return 0;
        });
        this.drop(home.getX() + 0.5, home.getZ() - 20.5, 0.0F);
        this.ctx.waitTicks(40);
        long left = this.on(p -> this.rec(p).termLeft);
        this.on(p -> {
            Breakout.debugSurrender(p);
            return 0;
        });
        this.live("явка", 2400, () -> this.on(p -> !Custody.debugBusy(p) && Life.debugIdle(p) && this.rec(p).stage == LawData.Record.COLONY));
        String end = this.on(p -> "в бегах " + this.rec(p).fugitive + ", срок был " + left + ", стал " + this.rec(p).termLeft);
        this.check("после явки: " + end, this.on(p -> !this.rec(p).fugitive && this.rec(p).termLeft <= left));
        this.after("явка");
    }

    private void run(List<String> only) {
        for (String how : List.of("лаз", "верёвка", "форма", "фургон", "пролом")) {
            if (only != null && !only.contains(how) && !only.contains("" + List.of("лаз", "верёвка", "форма", "фургон", "пролом").indexOf(how))) {
                continue;
            }

            this.camera(CameraType.THIRD_PERSON_BACK);
            this.calm();
            this.time(how.equals("фургон") ? 6200 : 16300);
            this.calm();
            boolean ok;
            switch (how) {
                case "верёвка" -> this.go(41.5, 1, 52, 90);
                case "форма" -> this.go(66.5, 1, 20.5, 180);
                case "лаз" -> this.go(43.5, 1, 37.5, 90);
                default -> this.go(75.5, 1, 20.5, 180);
            }

            this.ctx.waitTicks(how.equals("фургон") ? 500 : 60);
            if (how.equals("пролом")) {
                this.on(p -> {
                    Breakout.debugOut(p, true);
                    return 0;
                });
                ok = true;
            } else {
                ok = this.on(p -> Breakout.debugTry(p, how));
            }

            this.check("побег «" + how + "» начался", ok);
            if (!ok) {
                this.snap(how);
                continue;
            }

            this.live(how, 3000, () -> this.on(p -> Life.debugIdle(p) && !Breakout.debug(p).startsWith("погоня") && !Custody.debugBusy(p) && (!this.rec(p).fugitive || this.pick != 0 || !how.equals("пролом"))));
            LOG.info("DKM-LIFE после «{}»: {}", how, this.on(p -> "стадия " + this.rec(p).stage + ", в бегах " + this.rec(p).fugitive + " " + p.blockPosition().toShortString()));
            // не тот пароль на КПП — до ворот не дойти, это честный провал: карцер
            this.check(how + ": выбрался наружу", this.on(p -> this.rec(p).fugitive || this.rec(p).stage != LawData.Record.COLONY || this.rec(p).termAll > 480000L || how.equals("форма") && this.rec(p).shizo > 0L));
            // поймали у стен (срок прибавили) — должен сидеть в карцере, а не гулять по двору
            if (this.on(p -> this.rec(p).stage == LawData.Record.COLONY && this.rec(p).termAll > 480000L)) {
                this.check(how + ": пойман и доведён до карцера", this.on(p -> this.rec(p).shizo > 0L && this.rec(p).bads == 0));
            }

            this.after(how);
        }
    }
}

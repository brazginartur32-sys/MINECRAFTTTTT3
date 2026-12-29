package com.mavmavcat.domkredit.test;

import com.mavmavcat.domkredit.client.MenuScreen;
import com.mavmavcat.domkredit.law.Abroad;
import com.mavmavcat.domkredit.law.Campus;
import com.mavmavcat.domkredit.law.CampusPlan;
import com.mavmavcat.domkredit.law.Colony;
import com.mavmavcat.domkredit.law.Crime;
import com.mavmavcat.domkredit.law.Custody;
import com.mavmavcat.domkredit.law.LawData;
import com.mavmavcat.domkredit.law.LawService;
import com.mavmavcat.domkredit.law.Life;
import com.mavmavcat.domkredit.law.Office;
import com.mavmavcat.domkredit.law.PoliceHouse;
import com.mavmavcat.domkredit.law.President;
import com.mavmavcat.domkredit.law.Probe;
import com.mavmavcat.domkredit.law.Watch;
import com.mavmavcat.domkredit.rail.CityLife;
import com.mavmavcat.domkredit.rail.Country;
import com.mavmavcat.domkredit.rail.RailNet;
import com.mavmavcat.domkredit.rail.RailService;
import com.mavmavcat.domkredit.rail.Travel;
import com.mavmavcat.domkredit.road.RoadNet;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Новое в 1.31 на новом сиде: живая колония, рывок, койка и тревога в ШИЗО; патрули и приёмы в городе (-Ddkm.newsTest=colony|city). */
public class NewsClientGameTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("DKM-NEWS");
    private int failures;
    private TestSingleplayerContext sp;
    private ClientGameTestContext ctx;
    private int shot;
    private String only = "";

    private void check(String what, boolean ok) {
        if (ok) {
            LOG.info("DKM-NEWS OK: {}", what);
        } else {
            this.failures++;
            LOG.error("DKM-NEWS FAIL: {}", what);
        }
    }

    private <T> T on(Function<ServerPlayer, T> f) {
        return this.sp.getServer().computeOnServer((MinecraftServer s) -> f.apply(s.getPlayerList().getPlayers().get(0)));
    }

    private void run(java.util.function.Consumer<ServerPlayer> f) {
        this.on(p -> {
            f.accept(p);
            return 0;
        });
    }

    private LawData.Record rec(ServerPlayer p) {
        return LawData.get(p.level().getServer()).record(p.getUUID());
    }

    private void snap(String name) {
        String file = String.format(Locale.ROOT, "news_%03d", this.shot++);
        this.ctx.takeScreenshot(TestScreenshotOptions.of(file).withSize(640, 360));
        LOG.info("DKM-NEWS снимок {} {}", file, name);
    }

    private void camera(CameraType c) {
        this.ctx.runOnClient(mc -> mc.options.setCameraType(c));
    }

    private void go(double u, double y, double t, double lu, double lt) {
        this.run(p -> {
            Vec3 v = Campus.debugAt(p.level().getServer(), u, y, t);
            Vec3 to = Campus.debugAt(p.level().getServer(), lu, y, lt);
            p.teleportTo(p.level(), v.x, v.y, v.z, java.util.Set.of(), (float)Math.toDegrees(Math.atan2(v.x - to.x, to.z - v.z)), 4.0F, true);
        });
        this.ctx.waitTicks(6);
    }

    /** Встать рядом с человеком и смотреть на него. */
    private void beside(int who, double far) {
        this.run(p -> {
            Vec3 o = Probe.where(p, who);
            Vec3 best = null;
            for (int k = 0; k < 16 && best == null; k++) {
                Vec3 v = o.add(Math.cos(k * 0.4) * far, 0.0, Math.sin(k * 0.4) * far);
                if (p.level().noCollision(p, p.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(v).deflate(0.02)) && !p.level().getBlockState(BlockPos.containing(v).below()).isAir()
                    && p.level().clip(new net.minecraft.world.level.ClipContext(v.add(0.0, 1.5, 0.0), o.add(0.0, 1.5, 0.0), net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, p)).getType() == net.minecraft.world.phys.HitResult.Type.MISS) {
                    best = v;
                }
            }

            if (best != null) {
                p.teleportTo(p.level(), best.x, best.y, best.z, java.util.Set.of(), (float)Math.toDegrees(Math.atan2(best.x - o.x, o.z - best.z)), 4.0F, true);
            }
        });
        this.ctx.waitTicks(4);
    }

    private void time(int t) {
        this.sp.getServer().runOnServer(s -> {
            long d = s.overworld().getDayTime();
            long to = d - Math.floorMod(d, 24000L) + t;
            s.overworld().setDayTime(to < d ? to + 24000L : to);
        });
        this.ctx.waitTicks(24);
    }

    private boolean menu() {
        return this.ctx.computeOnClient(mc -> mc.screen instanceof MenuScreen);
    }

    /** Нажать вариант с этим текстом; пусто — первый. */
    private String press(String text) {
        String got = this.ctx.computeOnClient(mc -> {
            if (mc.screen instanceof MenuScreen s) {
                for (var w : s.children()) {
                    if (w instanceof Button b && b.active && b.getMessage().getString().contains(text)) {
                        String m = b.getMessage().getString();
                        b.onPress(null);
                        return m;
                    }
                }
            }

            return "";
        });
        this.ctx.waitTicks(4);
        return got;
    }

    private String state() {
        return this.on(p -> Life.debug(p) + " | " + Custody.debugStep(p) + " | поза " + Probe.mode(p));
    }

    private static String step(String s) {
        int i = s.indexOf(" уважение");
        int j = s.indexOf(" | ");
        return (i < 0 ? s : s.substring(0, i)) + (j < 0 ? "" : s.substring(j));
    }

    /** Ждать, снимая каждый новый шаг; в окнах жмёт первый вариант. */
    private boolean until(String what, int limit, BooleanSupplier done) {
        return this.until(what, limit, done, true, null);
    }

    private boolean until(String what, int limit, BooleanSupplier done, boolean answers, Runnable each) {
        String was = "";
        int since = 0;
        for (int i = 0; i < limit; i += 4) {
            this.ctx.waitTicks(4);
            since += 4;
            String now = this.state();
            String st = step(now).replaceAll("[0-9]+", "#");
            if (!st.equals(was) && since >= 8 || since >= 80) {
                was = st;
                since = 0;
                LOG.info("DKM-NEWS {} +{}: {}", what, i, now);
                this.snap(what);
            }

            if (answers && this.menu()) {
                LOG.info("DKM-NEWS {} выбор: {}", what, this.press(""));
            }

            if (each != null) {
                each.run();
            }

            if (done.getAsBoolean()) {
                this.check(what + " (" + i + " тиков)", true);
                this.snap(what + " — готово");
                return true;
            }
        }

        this.check(what + " — не дождались за " + limit + ": " + this.state(), false);
        this.snap(what + " — нет");
        return false;
    }

    private boolean idle() {
        return this.on(p -> Life.debugIdle(p) && !Custody.debugBusy(p));
    }

    private boolean asked(String id) {
        return this.only.isEmpty() || List.of(this.only.split(",")).contains(id);
    }

    private void watched(String what) {
        List<String> bad = this.on(p -> Watch.bad());
        this.check(what + ": никто не ходит по крышам и сквозь стены" + (bad.isEmpty() ? "" : " — " + String.join("; ", bad)), bad.isEmpty());
    }

    private void part(String id, Runnable what) {
        if (!this.asked(id)) {
            return;
        }

        LOG.info("DKM-NEWS ===== {} =====", id);
        try {
            what.run();
        } catch (RuntimeException x) {
            LOG.error("DKM-NEWS часть " + id, x);
            this.check(id + " — исключение " + x, false);
        }

        this.watched(id);
    }

    @Override
    public void runTest(ClientGameTestContext ctx) {
        String mode = System.getProperty("dkm.newsTest");
        if (mode == null) {
            return;
        }

        this.ctx = ctx;
        this.only = System.getProperty("dkm.only", "");
        String seed = System.getProperty("dkm.seed", "4242");
        ctx.runOnClient(mc -> {
            mc.options.renderDistance().set(6);
            mc.options.simulationDistance().set(6);
        });
        ctx.getInput().resizeWindow(256, 144);
        List<String> plan = CampusPlan.check();
        this.check("чертёж суда и колонии: " + plan, plan.isEmpty());
        try (TestSingleplayerContext world = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(seed)).create()) {
            this.sp = world;
            ctx.waitTicks(100);
            world.getServer().runCommand("gamemode spectator @p");
            world.getServer().runCommand("gamerule advance_time false");
            world.getServer().runCommand("gamerule spawn_mobs false");
            world.getServer().runCommand("time set 2000");
            boolean ready = false;
            for (int i = 0; i < 200 && !ready; i++) {
                ctx.waitTicks(60);
                ready = world.getServer().computeOnServer(PoliceHouse::ready);
            }

            this.check("участок построен: " + world.getServer().computeOnServer(PoliceHouse::debugBuild), ready);
            if (!ready) {
                return;
            }

            Watch.start();
            if (mode.contains("colony")) {
                this.colony();
            }

            if (mode.contains("city")) {
                this.city();
            }

            if (mode.contains("abroad")) {
                this.abroad();
            }
        }

        LOG.info("DKM-NEWS: ОШИБОК: {}", this.failures);
    }

    // ------------------------------------------------------------------ колония

    private void fresh() {
        for (int i = 0; i < 60 && !this.idle(); i++) {
            this.ctx.waitTicks(20);
        }

        this.run(p -> {
            LawData.Record r = this.rec(p);
            if (r.stage != LawData.Record.COLONY) {
                Colony.debugAdmit(p, 60);
            }

            r.shizo = 0L;
            r.bads = 0;
            r.termLeft = r.termAll = 480000L;
            r.rep = 0;
            r.sus = 0;
            r.snitch = 0;
            r.searched = true;
            Life.debugRest(p, 99999);
            p.setHealth(p.getMaxHealth());
            p.getFoodData().setFoodLevel(20);
        });
    }

    private void colony() {
        this.sp.getServer().runOnServer(Campus::want);
        boolean ok = false;
        for (int i = 0; i < 400 && !ok; i++) {
            this.ctx.waitTicks(20);
            ok = this.sp.getServer().computeOnServer(Campus::ready);
        }

        this.check("колония построена: " + this.sp.getServer().computeOnServer(Campus::debug), ok);
        if (!ok) {
            return;
        }

        this.sp.getServer().runCommand("gamemode survival @p");
        this.run(p -> {
            this.rec(p).returnPos = p.blockPosition().asLong();
            Colony.debugAdmit(p, 60);
            Life.debugRest(p, 99999);
        });
        this.ctx.waitTicks(120);
        this.time(13000);
        this.fresh();
        this.part("сценки", this::skits);
        this.part("замечают", this::seen);
        this.part("перекличка", this::roll);
        this.part("драка", this::fight);
        this.part("рывок", this::tug);
        this.part("разворот", this::turned);
        this.part("койка", this::bunk);
        this.part("тревога", this::alarm);
        this.part("срок", this::out);
        this.part("кабан", this::kaban);
        this.part("ночь", this::night);
        this.part("сгущёнка", this::milk);
        this.part("визит", this::visit);
        LOG.info("DKM-NEWS обходов {}, перестановок {}", Probe.detours(), Probe.jumps());
        this.check("переставлять людей пришлось редко: " + Probe.jumps(), Probe.jumps() < 4);
    }

    private void skits() {
        this.camera(CameraType.FIRST_PERSON);
        java.util.Map<String, Integer> when = java.util.Map.of("к столу", 6010, "бельё", 3000, "строчка", 4500, "вода", 16500, "обход начальника", 12600);
        for (String id : this.on(p -> Life.debugSkits())) {
            this.fresh();
            this.time(when.getOrDefault(id, 13000));
            this.fresh();
            boolean table = id.equals("к столу");
            boolean night = id.equals("вода");
            this.go(table ? 70.5 : night ? 50.5 : id.equals("строчка") ? 89.5 : id.equals("спорт") ? 72.0 : id.equals("на руках") ? 72.0 : 62.5, 1, table ? 31 : night ? 40.5 : id.equals("строчка") ? 24.5 : id.equals("спорт") ? 57.0 : id.equals("на руках") ? 41.5 : 34.0, 70, 40);
            // дать всем дойти до своих мест
            this.ctx.waitTicks(table ? 8 : 460);
            if (table) {
                this.time(6012);
            }

            if (id.equals("слух")) {
                this.run(p -> Probe.rumor(p, "win", 13));
            }

            boolean ok = false;
            for (int i = 0; i < 24 && !ok; i++) {
                ok = this.on(p -> Life.debugSkit(p, id));
                this.ctx.waitTicks(table ? 4 : 30);
            }

            this.check("сценка «" + id + "» началась; " + this.on(Probe::people), ok);
            if (!ok) {
                continue;
            }

            java.util.Set<String> said = new java.util.LinkedHashSet<>();
            for (int i = 0; i < 440 && this.on(p -> Life.debugPlaying().contains(id)); i++) {
                this.ctx.waitTicks(4);
                String now = this.on(p -> Probe.around(p, 60));
                for (String s : now.split("; ")) {
                    if (s.contains("«") && said.add(s.substring(s.indexOf('«')))) {
                        LOG.info("DKM-NEWS {} +{}: {}", id, i * 4, s);
                    }
                }

                if (i % 22 == 6) {
                    // камера — рядом с тем, кто занят
                    int who = this.on(p -> {
                        String l = Probe.people(p);
                        for (int k = 0; k < 15; k++) {
                            int at = l.indexOf(" " + k + ":");
                            int end = l.indexOf(" " + (k + 1) + ":");
                            if (at >= 0 && l.substring(at, end < 0 ? l.length() : end).contains("занят")) {
                                return k;
                            }
                        }

                        return l.startsWith("0:") && l.substring(0, l.indexOf(" 1:")).contains("занят") ? 0 : -1;
                    });
                    if (who >= 0) {
                        this.beside(who, 3.4);
                        this.snap("сценка " + id);
                    }
                }
            }

            boolean over = !this.on(p -> Life.debugPlaying().contains(id));
            this.check("сценка «" + id + "» закончилась, реплик " + said.size(), over && !said.isEmpty());
            this.ctx.waitTicks(30);
            String l = this.on(Probe::people);
            this.check("после «" + id + "» все свободны: " + l, !l.contains("занят") || !this.on(p -> Life.debugPlaying()).isEmpty());
        }

        // и само по себе: минута рядом с людьми — кто-нибудь да заговорит
        this.fresh();
        this.time(13000);
        this.fresh();
        this.go(60, 1, 30, 55, 31);
        int before = this.on(p -> Life.debugPlayed());
        this.ctx.waitTicks(1200);
        int after = this.on(p -> Life.debugPlayed());
        this.snap("минута на плацу");
        this.check("за минуту сценок само собой: " + (after - before), after - before >= 2);
    }

    private void seen() {
        this.camera(CameraType.FIRST_PERSON);
        this.fresh();
        this.time(13000);
        this.fresh();
        this.ctx.waitTicks(500);
        for (int i : new int[]{9, 13, 11, 1, 0}) {
            this.beside(i, 2.6);
            String got = "";
            for (int k = 0; k < 30 && got.isEmpty(); k++) {
                this.ctx.waitTicks(8);
                String now = this.on(p -> Probe.around(p, 5));
                got = now.contains("«") ? now : "";
            }

            this.snap("здоровается " + i);
            LOG.info("DKM-NEWS рядом с {}: {}", i, got);
            this.check("рядом с " + i + " не молчат", !got.isEmpty());
        }

        // присел несколько раз — присядут в ответ
        this.beside(14, 2.4);
        this.ctx.waitTicks(140);
        for (int i = 0; i < 5; i++) {
            this.ctx.getInput().holdKey(o -> o.keyShift);
            this.ctx.waitTicks(4);
            this.ctx.getInput().releaseKey(o -> o.keyShift);
            this.ctx.waitTicks(4);
        }

        this.ctx.waitTicks(6);
        LOG.info("DKM-NEWS присел: {}", this.<String>on(p -> Probe.around(p, 5)));
        this.snap("присел");
        // Зоя лечит
        this.run(p -> p.setHealth(8.0F));
        this.beside(1, 2.4);
        this.ctx.waitTicks(120);
        this.snap("Зоя");
        this.check("Зоя перевязала: здоровья " + this.on(p -> Math.round(p.getHealth())), this.on(p -> p.getHealth() > 14.0F));
    }

    private void roll() {
        this.camera(CameraType.THIRD_PERSON_BACK);
        this.fresh();
        this.time(9400);
        this.fresh();
        this.go(76.5, 1, 40.5, 70, 30);
        // конец смены: Дед с метлой мог остаться как раз на месте игрока
        this.time(10040);
        for (int i = 0; i < 40; i++) {
            this.ctx.waitTicks(10);
            if (i % 8 == 7) {
                LOG.info("DKM-NEWS строятся: {}", this.<String>on(Probe::people));
            }
        }

        String on = this.on(p -> Probe.onSpot(p, 70.5, 26.5));
        this.snap("строй ждёт");
        this.check("место игрока в строю свободно: «" + on + "»", on.isEmpty());
        this.go(70.5, 1, 27.6, 70.5, 20);
        this.ctx.getInput().holdKey(o -> o.keyUp);
        this.ctx.waitTicks(6);
        this.ctx.getInput().releaseKey(o -> o.keyUp);
        this.until("проверка", 2600, () -> this.on(p -> (this.rec(p).marks & 2) != 0 && Life.debugIdle(p)));
        LOG.info("DKM-NEWS после проверки: {}", this.<String>on(Probe::people));
        this.check("взысканий после проверки " + this.on(p -> this.rec(p).bads), this.on(p -> this.rec(p).bads == 0));
        on = this.on(p -> Probe.onSpot(p, 70.5, 26.5));
        this.check("и потом на нём никто не стоит: «" + on + "»", on.isEmpty());
    }

    private void fight() {
        this.camera(CameraType.THIRD_PERSON_BACK);
        // при инспекторе: крутят сразу
        this.fresh();
        this.time(13000);
        this.fresh();
        this.ctx.waitTicks(400);
        this.beside(8, 3.0);
        this.ctx.waitTicks(20);
        // подвести Серого: ударить первого, кто ближе
        int near = this.on(p -> {
            int best = 9;
            for (int i = 9; i <= 14; i++) {
                if (Probe.where(p, i).distanceTo(p.position()) < Probe.where(p, best).distanceTo(p.position())) {
                    best = i;
                }
            }

            return best;
        });
        this.beside(near, 1.8);
        this.ctx.waitTicks(10);
        LOG.info("DKM-NEWS бью {} при инспекторе: {}", near, this.<String>on(p -> Probe.around(p, 30)));
        for (int i = 0; i < 6 && this.on(p -> this.rec(p).shizo == 0L && !Life.debug(p).contains("ШИЗО")); i++) {
            this.run(p -> Probe.hit(p, near));
            this.ctx.waitTicks(14);
        }

        this.snap("удар при инспекторе");
        this.until("скрутили и довели до ШИЗО", 2600, () -> this.on(p -> this.rec(p).shizo > 0L) && this.idle());
        this.check("сидит в одиночке", this.on(p -> Colony.debug(p)).contains("ШИЗО") || this.on(p -> this.rec(p).shizo > 0L));
        // в глухом углу за библиотекой: никто не видит
        this.fresh();
        this.go(47.5, 1, 58.0, 50, 56);
        this.time(13000);
        this.fresh();
        this.ctx.waitTicks(300);
        this.beside(11, 1.8);
        this.ctx.waitTicks(10);
        LOG.info("DKM-NEWS бью Профессора без охраны: {}", this.<String>on(p -> Probe.around(p, 40)));
        for (int i = 0; i < 8; i++) {
            this.run(p -> Probe.hit(p, 11));
            this.ctx.waitTicks(14);
            if (i == 2) {
                this.snap("драка в библиотеке");
            }
        }

        LOG.info("DKM-NEWS драка: {}", this.state());
        this.until("драка кончилась", 3000, this::idle, true, () -> this.run(p -> Life.debugPunch(p)));
        LOG.info("DKM-NEWS после драки: {}, ШИЗО {}", this.state(), this.<Long>on(p -> this.rec(p).shizo));
    }

    /** Под конвоем в ШИЗО: рвётся трижды. */
    private void tug() {
        this.camera(CameraType.THIRD_PERSON_FRONT);
        this.fresh();
        this.time(13000);
        this.fresh();
        this.go(58.5, 1, 31.0, 80, 33);
        this.ctx.waitTicks(200);
        this.check("повели в ШИЗО", this.on(p -> Life.debugStart(p, "шизо")));
        int[] most = {0};
        int[] tick = {0};
        int[] drag = {0};
        java.util.Set<Integer> modes = new java.util.TreeSet<>();
        this.until("рвался по дороге, но довели", 4200, () -> {
            int n = this.on(Probe::tugs);
            if (n > most[0]) {
                most[0] = n;
                LOG.info("DKM-NEWS рывок {}: {}", n, this.state());
                this.snap("рывок " + n);
            }

            if (this.on(Probe::mode) == 27 && ++drag[0] % 5 == 0 && drag[0] <= 40) {
                this.snap("волоком " + drag[0]);
            }

            return this.on(p -> this.rec(p).shizo > 0L) && this.idle();
        }, true, () -> {
            modes.add(this.on(Probe::mode));
            boolean go = this.on(Probe::walking);
            if (go && ++tick[0] % 2 == 0) {
                this.ctx.getInput().holdKey(o -> o.keyJump);
            } else {
                this.ctx.getInput().releaseKey(o -> o.keyJump);
            }
        });
        this.ctx.getInput().releaseKey(o -> o.keyJump);
        this.check("рванулся " + most[0] + " раза; позы " + modes, most[0] >= 3 && modes.contains(21) && modes.contains(27));
        this.check("в одиночке, на своих ногах", this.on(p -> !p.isPassenger() && this.rec(p).shizo > 0L));
    }

    /** Ведут в карцер, а завыла сирена: разворот в подвал, после отбоя — в карцер один раз. */
    private void turned() {
        this.camera(CameraType.THIRD_PERSON_FRONT);
        this.fresh();
        this.time(13000);
        this.fresh();
        this.go(58.5, 1, 31.0, 80, 33);
        this.ctx.waitTicks(200);
        this.check("повели в ШИЗО", this.on(p -> Life.debugStart(p, "шизо")));
        this.until("ведут", 1500, () -> this.on(Probe::walking));
        this.ctx.waitTicks(30);
        this.run(p -> Life.debugWar(true, 5));
        boolean[] cell = {false};
        this.until("развернули в подвал", 2400, () -> this.on(p -> p.getY() < Campus.debugAt(p.level().getServer(), 0, 0, 0).y - 2.0 && !p.isPassenger()), true, () -> cell[0] |= this.inCell());
        this.check("в карцер по дороге не заводили", !cell[0]);
        this.snap("разворот: внизу");
        this.check("наказание ждёт: " + this.<Long>on(p -> this.rec(p).shizo), this.on(p -> this.rec(p).shizo > 0L));
        this.ctx.waitTicks(60);
        this.run(p -> Life.debugWar(false, 5));
        int[] in = {0};
        boolean[] was = {false};
        this.until("после отбоя — в карцер", 5200, () -> this.inCell() && this.idle() && this.on(p -> !p.isPassenger()), false, () -> {
            boolean now = this.inCell();
            in[0] += now && !was[0] ? 1 : 0;
            was[0] = now;
            if (this.menu()) {
                this.press("Пошли");
            }
        });
        this.check("завели один раз: " + in[0], in[0] <= 1 && this.on(p -> this.rec(p).shizo > 0L));
    }

    private void jail(int hours) {
        this.fresh();
        this.run(p -> {
            this.rec(p).shizo = hours * 1000L;
            Life.debugRest(p, 99999);
        });
        this.go(92.5, 1, 36.6, 88, 36.6);
        this.ctx.waitTicks(20);
    }

    /** Койка днём: лечь, дождаться обхода, встать — и ещё раз, чтобы попасться. */
    private void bunk() {
        this.camera(CameraType.THIRD_PERSON_BACK);
        this.time(4000);
        this.jail(6);
        this.run(p -> Probe.bunk(p, 94, 1, 35));
        this.ctx.waitTicks(20);
        this.snap("лёг");
        this.check("лежит на койке: поза " + this.on(Probe::mode), this.on(Probe::mode) == 9);
        long was = this.on(p -> this.rec(p).shizo);
        this.until("обход: проспал", 1600, this::idle);
        LOG.info("DKM-NEWS карцер был {}, стал {}", was, this.<Long>on(p -> this.rec(p).shizo));
        // прыжок — встал
        this.ctx.waitTicks(20);
        this.run(p -> Probe.bunk(p, 94, 1, 35));
        this.ctx.waitTicks(30);
        this.ctx.getInput().holdKey(o -> o.keyJump);
        this.ctx.waitTicks(6);
        this.ctx.getInput().releaseKey(o -> o.keyJump);
        this.ctx.waitTicks(10);
        this.check("прыжком встал с койки", this.on(p -> !p.isPassenger()));
        this.until("обход мимо", 900, this::idle);
        // перестук
        this.run(p -> Probe.bunk(p, 92, 2, 38));
        this.until("перестук", 900, this::idle);
    }

    private void alarm() {
        this.camera(CameraType.THIRD_PERSON_FRONT);
        this.time(4000);
        this.jail(6);
        this.run(p -> Life.debugWar(true, 5));
        this.until("из ШИЗО — в подвал", 2400, () -> this.on(p -> p.getY() < Campus.debugAt(p.level().getServer(), 0, 0, 0).y - 2.0 && !p.isPassenger()));
        this.ctx.waitTicks(60);
        this.snap("в подвале");
        LOG.info("DKM-NEWS в подвале: {}", this.<String>on(Probe::people));
        this.run(p -> Life.debugWar(false, 5));
        this.until("после отбоя — обратно в ШИЗО", 4200, () -> this.on(p -> !Life.debug(p).contains("тревога") && this.rec(p).shizo > 0L && p.getY() > Campus.debugAt(p.level().getServer(), 0, 0, 0).y - 0.5) && this.idle() && this.inCell());
        this.check("досиживает: " + this.on(p -> this.rec(p).shizo), this.on(p -> this.rec(p).shizo > 0L) && this.inCell());
    }

    private boolean inCell() {
        return this.on(p -> {
            Vec3 a = Campus.debugAt(p.level().getServer(), 0, 0, 0);
            double u = p.getX() - a.x;
            double t = p.getZ() - a.z;
            return u > 87.5 && u < 97.0 && t > 33.5 && t < 38.8;
        });
    }

    private void out() {
        this.camera(CameraType.THIRD_PERSON_BACK);
        this.time(4000);
        this.jail(1);
        this.run(p -> this.rec(p).shizo = 60L);
        // срок идёт по календарю: на эту часть время снова пускаем
        this.sp.getServer().runCommand("gamerule advance_time true");
        this.until("выпускают", 500, () -> this.on(p -> Life.debug(p).contains("из ШИЗО")));
        this.until("открыли дверь", 700, () -> this.on(p -> Life.debug(p).contains("выходит")));
        this.ctx.waitTicks(20);
        this.snap("дверь");
        this.until("вышел (или вывели)", 1600, () -> this.idle() && !this.inCell());
        this.sp.getServer().runCommand("gamerule advance_time false");
        this.check("срок ШИЗО снят, взысканий 0", this.on(p -> this.rec(p).shizo == 0L && this.rec(p).bads == 0));
        // карцер кончился после отбоя: ведут до койки, а не ловят на пороге
        this.time(17500);
        this.jail(1);
        this.run(p -> {
            this.rec(p).marks = 0;
            this.rec(p).shizo = 60L;
        });
        this.sp.getServer().runCommand("gamerule advance_time true");
        this.until("ночью выпускают", 500, () -> this.on(p -> Life.debug(p).contains("из ШИЗО")));
        this.until("ночью довели до койки", 1600, () -> this.idle() && !this.inCell());
        this.check("ночь после ШИЗО: у своей койки", this.at(45.5, 37.5, 3.0));
        // из медчасти после отбоя: дают дойти, потом ловят
        this.go(56.5, 1, 20.5, 50, 30);
        this.run(p -> Probe.pass(p));
        int[] n = {0};
        for (int i = 0; i < 40; i++) {
            this.ctx.waitTicks(10);
            n[0] += this.on(p -> Life.debug(p).contains("прогулка")) ? 1 : 0;
        }

        this.check("отпустили во двор — двадцать секунд не трогают", n[0] == 0);
        this.sp.getServer().runCommand("gamerule advance_time false");
        this.check("ночь после ШИЗО: без взысканий", this.on(p -> this.rec(p).bads == 0 && this.rec(p).shizo == 0L));
        this.fresh();
    }

    private boolean at(double u, double t, double far) {
        return this.on(p -> {
            Vec3 a = Campus.debugAt(p.level().getServer(), 0, 0, 0);
            return Math.hypot(p.getX() - a.x - u, p.getZ() - a.z - t) < far;
        });
    }

    /** После отбоя во дворе: луч, инспектор, пустая койка — и как из этого выкручиваются. */
    private void night() {
        this.camera(CameraType.THIRD_PERSON_BACK);
        this.fresh();
        this.time(16700);
        this.fresh();
        // замер на пути луча — луч проходит мимо
        this.run(p -> this.rec(p).doll = true);
        this.go(70.5, 1, 27.5, 67, 18);
        this.ctx.getInput().holdKey(o -> o.keyShift);
        int[] n = {0};
        for (int i = 0; i < 75; i++) {
            this.ctx.waitTicks(10);
            if (i % 5 == 0) {
                this.snap("присел " + this.on(p -> Probe.spot()));
            }

            n[0] += this.on(p -> Life.debug(p).contains("прогулка")) ? 1 : 0;
        }

        this.check("присел и замер — не тронули: " + this.state(), n[0] == 0);
        this.ctx.getInput().releaseKey(o -> o.keyShift);
        // стоит столбом — высветят
        this.until("высветили", 1200, () -> this.on(p -> Life.debug(p).contains("прогулка")));
        this.until("довели до койки", 2400, () -> this.idle());
        this.check("в бараке у своей койки", this.at(45.5, 37.5, 3.0));
        this.check("куклу на койке нашли", this.on(p -> !this.rec(p).doll));
        this.check("встал, а не ползёт: " + this.ctx.computeOnClient(mc -> mc.player.getSwimAmount(1.0F)), this.ctx.computeOnClient(mc -> mc.player.getSwimAmount(1.0F) < 0.05F));
        LOG.info("DKM-NEWS после прогулки: взысканий {}, ШИЗО {}", this.<Integer>on(p -> this.rec(p).bads), this.<Long>on(p -> this.rec(p).shizo));
        this.check("с первого раза — не в ШИЗО", this.on(p -> this.rec(p).shizo == 0L));
        // успел нырнуть в барак
        this.fresh();
        this.go(50.5, 1, 32.5, 50.5, 40);
        this.run(p -> Probe.raise(p, 2));
        this.ctx.waitTicks(16);
        this.go(50.5, 1, 38.5, 45, 38);
        this.until("успел в барак", 600, this::idle);
        this.check("успел — без взыскания", this.on(p -> this.rec(p).bads == 0 && this.rec(p).shizo == 0L));
        // сам присел: ведут без наручников, без взыскания
        this.fresh();
        this.run(p -> this.rec(p).marks = 0);
        this.go(61.5, 1, 27.5, 50, 30);
        this.run(p -> Probe.raise(p, 1));
        this.ctx.getInput().holdKey(o -> o.keyShift);
        this.ctx.waitTicks(40);
        this.ctx.getInput().releaseKey(o -> o.keyShift);
        this.until("сам присел — отвели", 2400, this::idle);
        this.check("на первый раз простили: взысканий " + this.on(p -> this.rec(p).bads), this.on(p -> this.rec(p).bads == 0));
        // второй раз за ночь
        this.fresh();
        this.go(66.5, 1, 30.5, 50, 30);
        this.run(p -> Probe.raise(p, 0));
        this.until("второй раз — в ШИЗО", 2600, () -> this.idle() && this.inCell());
        this.check("второй раз за ночь — ШИЗО " + this.on(p -> this.rec(p).shizo), this.on(p -> this.rec(p).shizo > 0L));
    }

    /** Лёха, кладовая, банка, барак. */
    private void milk() {
        this.camera(CameraType.FIRST_PERSON);
        this.fresh();
        this.time(13000);
        this.fresh();
        this.go(68.5, 1, 30.5, 60, 30);
        this.check("Лёха подошёл с делом", this.on(p -> Life.debugStart(p, "сгущёнка")));
        this.until("договорились", 700, this::idle);
        // сразу после отбоя ещё никого не ловят: инспектор уходит от окон столовой к бараку
        this.time(16100);
        this.go(72.5, 1, 44.5, 72.5, 46);
        this.run(p -> this.rec(p).doll = true);
        this.ctx.getInput().holdKey(o -> o.keyShift);
        for (int i = 0; i < 90 && this.on(p -> Probe.near(p, 8, 15.0)); i++) {
            this.ctx.waitTicks(10);
        }

        this.time(16700);

        LOG.info("DKM-NEWS инспектор ушёл: {}", this.<String>on(p -> Life.debug(p)));
        for (int i = 0; i < 5 && this.on(p -> !Life.debug(p).contains("сгущёнки")); i++) {
            this.run(p -> Probe.tap(p, 72, 1, 45));
            this.ctx.waitTicks(20);
            this.snap("бочка");
        }

        this.check("банка у игрока: " + this.on(Life::debug), this.on(p -> Life.debug(p).contains("сгущёнки")));
        this.ctx.getInput().releaseKey(o -> o.keyShift);
        this.go(50.5, 1, 38.5, 45, 38);
        int rep = this.on(p -> this.rec(p).rep);
        this.until("барак ест сгущёнку", 900, () -> this.idle() && this.on(p -> !Life.debug(p).contains("сгущёнки")));
        this.check("уважение выросло: " + rep + " → " + this.on(p -> this.rec(p).rep), this.on(p -> this.rec(p).rep > rep));
    }

    private void kaban() {
        this.camera(CameraType.FIRST_PERSON);
        this.fresh();
        this.time(13000);
        this.fresh();
        this.run(p -> {
            this.rec(p).bads = 2;
            this.rec(p).sus = 40;
            p.getInventory().add(new ItemStack(Items.COOKIE, 3));
        });
        this.ctx.waitTicks(300);
        this.beside(8, 2.2);
        this.run(p -> Probe.talk(p, 8));
        this.ctx.waitTicks(12);
        this.snap("Кабан");
        this.check("угостил: " + this.press("Угостить"), this.on(p -> this.rec(p).sus < 40));
        this.ctx.waitTicks(10);
        this.snap("Кабан ест");
        String work = this.press("Отработать");
        this.check("взялся отрабатывать: " + work, !work.isEmpty());
        int[] k = {0};
        this.until("подмёл и взыскание сняли", 3000, () -> this.idle() && this.on(p -> this.rec(p).bads == 1), true, () -> {
            if (++k[0] % 12 == 0) {
                this.run(p -> Life.debugFollow(p));
            }
        });
    }

    // ------------------------------------------------------------------ город

    private void street() {
        BlockPos at = this.on(p -> {
            RoadNet net = RoadNet.get(p.level().getServer());
            RoadNet.Node st = net.nodes.stream().filter(n -> n.type == RoadNet.POLICE).findFirst().orElseThrow();
            RoadNet.Node best = null;
            double cost = 1.0E9;
            for (RoadNet.Node n : net.nodes) {
                double d = Math.hypot(n.x - st.x, n.z - st.z);
                if (n != st && d > 70.0 && d < cost) {
                    cost = d;
                    best = n;
                }
            }

            return best == null ? new BlockPos(st.x + 60, st.y, st.z) : new BlockPos(best.x, best.y, best.z);
        });
        this.sp.getServer().runCommand("gamemode spectator @p");
        this.sp.getServer().runCommand("tp @p " + at.getX() + " " + (at.getY() + 12) + " " + at.getZ());
        this.ctx.waitTicks(200);
        this.sp.getServer().runCommand("gamemode survival @p");
        this.sp.getServer().runCommand("effect give @p minecraft:slow_falling 12 0 true");
        this.ctx.waitTicks(160);
        this.sp.getServer().runCommand("time set 3000");
    }

    private void clean() {
        this.run(p -> {
            Probe.stop(p);
            LawService.debugFree(p);
            LawData.Record r = this.rec(p);
            r.convictions = 0;
            r.resisted = 0;
            p.setHealth(p.getMaxHealth());
        });
        this.ctx.waitTicks(20);
    }

    private static final String[] STYLE = {"на колени", "подсечка", "залом", "бросок", "на капот", "к стене", "спецназ"};

    private void city() {
        this.camera(CameraType.THIRD_PERSON_FRONT);
        this.street();
        BlockPos home = this.on(p -> p.blockPosition());
        this.part("патруль", () -> {
            this.clean();
            boolean ok = this.on(Probe::beat);
            this.check("пеший патруль вышел", ok);
            this.ctx.waitTicks(200);
            LOG.info("DKM-NEWS патрульных {}: {}", this.<Integer>on(Probe::beats), this.<String>on(p -> Probe.around(p, 60)));
            this.snap("патруль");
            this.sp.getServer().runCommand("execute at @p run summon minecraft:villager ~1.5 ~ ~ {NoAI:1b}");
            this.ctx.waitTicks(10);
            for (int i = 0; i < 6 && !this.on(LawService::jailed); i++) {
                this.run(p -> {
                    var l = p.level().getEntitiesOfClass(net.minecraft.world.entity.npc.villager.Villager.class, p.getBoundingBox().inflate(4.0));
                    if (!l.isEmpty()) {
                        p.attack(l.get(0));
                    }
                });
                this.ctx.waitTicks(16);
            }

            this.snap("ударил при патруле");
            LOG.info("DKM-NEWS после удара: {} | {}", this.<String>on(Custody::debug), this.<String>on(p -> Probe.around(p, 40)));
            this.until("взяли на месте", 900, () -> this.on(LawService::jailed));
            this.until("довезли до участка", 4000, () -> !this.on(Custody::debugBusy) && this.on(p -> this.rec(p).stage != LawData.Record.TAKEN));
            this.sp.getServer().runCommand("kill @e[type=minecraft:villager]");
        });
        this.part("крик", () -> {
            for (int k = 0; k < 2; k++) {
                boolean stay = k == 0;
                this.sp.getServer().runCommand("tp @p " + home.getX() + " " + (home.getY() + 1) + " " + home.getZ());
                this.clean();
                this.ctx.waitTicks(40);
                boolean out = this.on(Probe::beat);
                this.sp.getServer().runCommand("execute at @p run summon minecraft:villager ~1.5 ~ ~ {NoAI:1b}");
                boolean ran = false;
                for (int i = 0; i < 20 && !ran; i++) {
                    // выходят метрах в тридцати: крик слышно, когда подойдут ближе
                    this.ctx.waitTicks(10);
                    ran = this.on(p -> {
                        var l = p.level().getEntitiesOfClass(net.minecraft.world.entity.npc.villager.Villager.class, p.getBoundingBox().inflate(4.0));
                        return !l.isEmpty() && Probe.heard(p, l.get(0));
                    });
                }

                this.check("крик услышали (" + (stay ? "остался" : "ушёл") + ")", out && ran);
                if (stay) {
                    this.until("прибежали и взяли", 700, () -> this.on(p -> LawService.wanted(p) || LawService.jailed(p)));
                } else {
                    this.sp.getServer().runCommand("execute at @p run tp @p ~45 ~20 ~");
                    this.sp.getServer().runCommand("effect give @p minecraft:slow_falling 20 0 true");
                    this.ctx.waitTicks(360);
                    this.snap("ушёл");
                    this.check("ушёл до них — дела нет", this.on(p -> !LawService.wanted(p) && !LawService.jailed(p)));
                }

                this.clean();
                this.sp.getServer().runCommand("kill @e[type=minecraft:villager]");
            }
        });
        for (int s = 0; s < STYLE.length; s++) {
            int style = s;
            this.part(STYLE[s], () -> {
                this.sp.getServer().runCommand("tp @p " + home.getX() + " " + (home.getY() + 1) + " " + home.getZ());
                this.clean();
                this.ctx.waitTicks(60);
                this.run(p -> {
                    Probe.grab(style);
                    LawData.Record r = this.rec(p);
                    r.convictions = style >= 3 ? 3 : 0;
                    LawService.debugWanted(p, style == 6 ? Crime.BLAST : Crime.BREAKING, 4, style == 6 ? 40 : 6);
                });
                boolean took = this.until("взяли: " + STYLE[style], 2600, () -> this.on(LawService::jailed), true, null);
                if (took) {
                    LOG.info("DKM-NEWS приём {}: вышел {}", STYLE[style], Probe.grab());
                    this.check("приём тот: " + Probe.grab(), Probe.grab() == style || style == 4 || style == 5);
                    this.until("увезли: " + STYLE[style], 1500, () -> this.on(p -> Custody.debugStep(p)).contains("едут") || !this.on(Custody::debugBusy));
                }

                this.run(p -> Probe.grab(-1));
            });
        }

        this.part("протокол", () -> this.protocol(home));
        this.part("судимость", this::record);
        this.part("рада", this::rada);
        this.part("порядок", this::order);
        this.part("подвал", this::cellar);
        this.part("соседи", this::neighbours);
        this.part("слезай", this::climb);
    }

    /** Весь путь с новыми мелочами: упёрся, спросил, сфотографировали, вода, звонок, запись, сделка, вопрос на память. */
    private void protocol(BlockPos home) {
        this.sp.getServer().runCommand("tp @p " + home.getX() + " " + (home.getY() + 1) + " " + home.getZ());
        this.clean();
        this.ctx.waitTicks(60);
        this.run(p -> {
            Probe.grab(-1);
            LawData.Record r = this.rec(p);
            r.convictions = 0;
            r.mug = 0;
            r.cleanFor = r.cleanAt = 0L;
            com.mavmavcat.domkredit.bank.Wallet.earn(p, 3000, "тест");
            LawService.debugWanted(p, Crime.BREAKING, 4, 6);
        });
        int[] tick = {0};
        this.until("бежит и упирается", 2600, () -> this.on(LawService::jailed) && this.on(p -> Custody.debugStep(p)).contains("подходят"), false, () -> {
            String st = this.on(p -> Custody.debugStep(p));
            this.ctx.getInput().releaseKey(o -> o.keyJump);
            if (st.contains("реакция") && ++tick[0] % 2 == 0) {
                this.ctx.getInput().holdKey(o -> o.keyJump);
            }
        });
        this.ctx.getInput().releaseKey(o -> o.keyJump);
        this.until("разговор у машины", 1800, () -> this.on(p -> Custody.debugStep(p)).contains("едут"), false, () -> {
            if (this.menu()) {
                this.snap("окно у машины");
                String g = this.press("жмут");
                LOG.info("DKM-NEWS нажали: {}", g.isEmpty() ? this.press("") : g);
            }
        });
        this.until("фото и камера", 4200, () -> !this.on(Custody::debugBusy) && this.on(p -> this.rec(p).stage == LawData.Record.HELD), false, () -> {
            if (this.menu()) {
                this.snap("окно фото");
                String g = this.press("рожу");
                LOG.info("DKM-NEWS нажали: {}", g.isEmpty() ? this.press("") : g);
            }
        });
        this.check("фото в деле: " + this.<Integer>on(p -> this.rec(p).mug), this.on(p -> this.rec(p).mug == 3));
        this.run(p -> {
            this.rec(p).evidence = 2;
            Custody.debugHurry(p);
        });
        java.util.Set<String> asked = new java.util.LinkedHashSet<>();
        this.until("допрос", 5200, () -> this.on(p -> this.rec(p).heard), false, () -> {
            if (this.menu() && ++tick[0] % 6 == 0) {
                String g = "";
                for (String k : new String[]{"воды", "запись", "звонок", "Помогу", "» ", "«", ""}) {
                    g = k.equals("» ") ? "" : this.press(k);
                    if (!g.isEmpty()) {
                        break;
                    }
                }

                asked.add(g);
                this.snap("допрос: " + g);
            }
        });
        LOG.info("DKM-NEWS допрос: {}", asked);
        this.check("сделка, звонок и вопрос на память", this.on(p -> this.rec(p).deal && this.rec(p).called) && asked.stream().anyMatch(q -> q.contains("ночи")));
    }

    private void record() {
        this.clean();
        this.run(p -> com.mavmavcat.domkredit.law.Convict.debugSet(p, 60L));
        this.check("судимость видна: " + this.<String>on(com.mavmavcat.domkredit.law.Convict::debug), this.on(com.mavmavcat.domkredit.law.Convict::active));
        String no = this.on(p -> com.mavmavcat.domkredit.work.JobService.take(p, com.mavmavcat.domkredit.work.JobType.GUARD));
        this.check("в охрану не взяли: " + no, no.contains("судим"));
        this.sp.getServer().runCommand("gamerule advance_time true");
        this.ctx.waitTicks(160);
        this.sp.getServer().runCommand("gamerule advance_time false");
        this.check("погасилась: " + this.<String>on(com.mavmavcat.domkredit.law.Convict::debug), !this.on(com.mavmavcat.domkredit.law.Convict::active));
        String ok = this.on(p -> com.mavmavcat.domkredit.work.JobService.take(p, com.mavmavcat.domkredit.work.JobType.GUARD));
        this.check("а теперь взяли: " + ok, ok.contains("приняты"));
    }

    private void eye(double u, double y, double t, double u2, double y2, double t2, String name) {
        Vec3 a = this.sp.getServer().computeOnServer(q -> com.mavmavcat.domkredit.law.Rada.debugAt(q, u, y, t));
        Vec3 b = this.sp.getServer().computeOnServer(q -> com.mavmavcat.domkredit.law.Rada.debugAt(q, u2, y2, t2));
        this.sp.getServer().runCommand(String.format(java.util.Locale.ROOT, "tp @p %.2f %.2f %.2f facing %.2f %.2f %.2f", a.x, a.y, a.z, b.x, b.y, b.z));
        this.ctx.waitTicks(36);
        this.snap("рада: " + name);
    }

    private void stand(double u, double y, double t, net.minecraft.core.Direction look) {
        this.run(p -> {
            Vec3 v = com.mavmavcat.domkredit.law.Rada.debugAt(p.level().getServer(), u, y, t);
            p.teleportTo(p.level(), v.x, v.y, v.z, java.util.Set.of(), com.mavmavcat.domkredit.law.Rada.debugYaw(p.level().getServer(), look), 5.0F, true);
        });
        this.ctx.waitTicks(12);
    }

    /** Верховная Рада: место в стороне от дорог, комнаты, трибуна, голосование, балкон, стол и карта. */
    private void rada() {
        this.clean();
        this.sp.getServer().runCommand("gamemode spectator @p");
        this.time(5000);
        this.camera(CameraType.FIRST_PERSON);
        boolean ok = false;
        for (int i = 0; i < 240 && !ok; i++) {
            this.ctx.waitTicks(20);
            ok = this.sp.getServer().computeOnServer(com.mavmavcat.domkredit.law.Rada::ready);
        }

        String at = this.sp.getServer().computeOnServer(com.mavmavcat.domkredit.law.Rada::debug);
        this.check("построена: " + at, ok);
        if (!ok) {
            return;
        }

        int clash = this.sp.getServer().computeOnServer(q -> com.mavmavcat.domkredit.law.Rada.debugClash(q, 10));
        this.check("дорог и рельсов ближе десяти блоков: " + clash, clash == 0);
        this.eye(24.5, 16.0, -16.0, 24.5, 9.0, 20.0, "подлёт");
        this.ctx.waitTicks(80);
        this.eye(24.5, 16.0, -18.0, 24.5, 9.0, 20.0, "фасад");
        int wrong = this.sp.getServer().computeOnServer(com.mavmavcat.domkredit.law.Rada::debugWrong);
        this.check("блоков не по чертежу: " + wrong, wrong < 30);
        this.eye(-6.0, 32.0, -4.0, 26.0, 10.0, 34.0, "сверху");
        this.eye(24.5, 1.4, 12.5, 24.5, 2.6, 30.0, "вестибюль");
        this.eye(7.5, 1.4, 13.0, 40.0, 3.0, 18.0, "лестницы");
        this.eye(24.5, 4.0, 23.0, 24.5, 4.0, 45.0, "зал от входа");
        this.eye(24.5, 4.5, 43.6, 24.5, 5.0, 24.0, "зал от президиума");
        this.eye(24.5, 1.0, 36.0, 24.5, 20.0, 33.0, "купол");
        this.eye(24.5, 8.8, 12.4, 24.5, 9.0, 20.0, "кабинет");
        this.eye(33.5, 9.4, 19.4, 16.0, 8.5, 13.0, "кабинет сбоку");
        this.eye(6.0, 9.0, 17.0, 11.0, 8.8, 14.0, "приёмная");
        this.eye(5.6, 9.2, 22.6, 10.5, 8.5, 29.0, "спальня");
        this.eye(5.6, 9.2, 40.5, 10.5, 8.5, 47.5, "сад");
        this.eye(42.6, 9.4, 23.0, 38.5, 9.0, 37.0, "совбез");
        this.eye(37.6, 9.2, 41.5, 24.0, 3.0, 36.0, "ложа прессы");
        this.eye(6.0, 1.4, 22.6, 11.0, 1.8, 28.0, "столовая");
        this.eye(8.5, 1.4, 40.6, 8.5, 2.6, 45.0, "пресс-центр");
        this.eye(30.5, -4.2, 45.5, 18.0, -4.0, 38.0, "бункер");
        this.eye(39.0, 1.6, 47.0, 30.0, 0.0, 47.8, "спуск");
        // пешком: с площади в зал, на второй этаж и в бункер
        this.sp.getServer().runCommand("gamemode survival @p");
        this.run(p -> President.command(p, 1));
        this.run(p -> President.debugSet(p.level().getServer(), 70, 6000, 80));
        this.stand(24.5, 8.0, 15.5, net.minecraft.core.Direction.SOUTH);
        this.check("стол открывает кабинет", this.on(p -> com.mavmavcat.domkredit.law.Rada.debugUse(p, 24, 8, 17)));
        this.ctx.waitTicks(6);
        this.check("окно кабинета", this.menu());
        this.shut();
        this.check("карта Совбеза", this.on(p -> com.mavmavcat.domkredit.law.Rada.debugUse(p, 38, 10, 37)));
        this.shut();
        this.stand(24.5, 1.0, 39.5, net.minecraft.core.Direction.NORTH);
        this.ctx.waitTicks(30);
        this.check("депутаты в зале: " + this.<String>on(p -> com.mavmavcat.domkredit.law.Rada.debug(p.level().getServer())), this.on(p -> p.level().getEntitiesOfClass(com.mavmavcat.domkredit.entity.OfficerEntity.class, p.getBoundingBox().inflate(24.0)).size()) >= 14);
        this.check("трибуна", this.on(p -> com.mavmavcat.domkredit.law.Rada.debugUse(p, 24, 1, 38)));
        this.ctx.waitTicks(6);
        this.snap("трибуна");
        this.shut();
        LOG.info("DKM-NEWS речь: {}", this.<String>on(p -> Office.debugPress(p, "трибуна", "Выступить")));
        this.ctx.waitTicks(10);
        this.check("речь началась", this.on(Custody::debugBusy));
        this.until("речь окончена", 700, () -> !this.on(Custody::debugBusy), true, () -> {
            if (this.menu()) {
                this.snap("вопрос из зала");
                this.press("");
            }
        });
        LOG.info("DKM-NEWS голосование: {}", this.<String>on(p -> Office.debugPress(p, "парламент", "Кекс каждое")));
        this.ctx.waitTicks(16);
        this.snap("голосуют");
        this.stand(24.5, 1.0, 34.5, net.minecraft.core.Direction.SOUTH);
        this.snap("табло");
        this.stand(24.5, 8.0, 10.5, net.minecraft.core.Direction.NORTH);
        LOG.info("DKM-NEWS балкон: {}", this.<String>on(p -> Office.debugPress(p, "балкон", "Обратиться")));
        this.ctx.waitTicks(40);
        this.snap("балкон");
        this.until("речь с балкона окончена", 700, () -> !this.on(Custody::debugBusy), true, () -> {
            if (this.menu()) {
                this.press("");
            }
        });
        LOG.info("DKM-NEWS кортеж: {}", this.<String>on(p -> Office.debugPress(p, "кортеж", "Мой кабинет")));
        this.until("довезли в кабинет", 200, () -> !this.on(Custody::debugBusy), true, null);
        this.check("стоит в кабинете", this.on(p -> p.position().distanceTo(com.mavmavcat.domkredit.law.Rada.debugAt(p.level().getServer(), 24.5, 8.0, 15.5)) < 3.0));
        for (double[] w : new double[][]{{24.5, 1.0, 4.5, 0}, {13.4, 1.0, 19.5, 1}, {35.4, 1.0, 47.6, 1}}) {
            this.stand(w[0], w[1], w[2], w[3] == 0 ? net.minecraft.core.Direction.SOUTH : net.minecraft.core.Direction.WEST);
            this.ctx.getInput().holdKey(o -> o.keyUp);
            this.ctx.getInput().holdKey(o -> o.keyJump);
            this.ctx.waitTicks(w[3] == 0 ? 90 : 50);
            this.ctx.getInput().releaseKey(o -> o.keyUp);
            this.ctx.getInput().releaseKey(o -> o.keyJump);
            this.ctx.waitTicks(10);
            double[] end = this.on(p -> new double[]{p.getY() - com.mavmavcat.domkredit.law.Rada.debugAt(p.level().getServer(), 0, 0, 0).y, p.position().distanceTo(com.mavmavcat.domkredit.law.Rada.debugAt(p.level().getServer(), w[0], w[1], w[2]))});
            this.check(String.format(java.util.Locale.ROOT, "прошёл от (%.0f, %.0f, %.0f): высота %.1f, путь %.1f", w[0], w[1], w[2], end[0], end[1]), w[2] < 10.0 ? end[1] > 12.0 : w[0] < 20.0 ? end[0] > 7.5 : end[0] < -4.0);
        }

        this.run(p -> President.command(p, 2));
        this.sp.getServer().runCommand("gamemode spectator @p");
    }

    /** Законы вне домов из каталога: убийство, поджог, похищение, взрыв, шум, мелкие толчки. */
    private void order() {
        this.camera(CameraType.THIRD_PERSON_BACK);
        for (int k = Integer.getInteger("dkm.from", 0); k < 6; k++) {
            this.clean();
            this.street();
            this.sp.getServer().runCommand("gamemode survival @p");
            this.sp.getServer().runCommand("kill @e[type=minecraft:villager]");
            this.ctx.waitTicks(20);
            this.run(p -> {
                for (int i = 0; i < 2; i++) {
                    net.minecraft.world.entity.npc.villager.Villager v = net.minecraft.world.entity.EntityType.VILLAGER.create(p.level(), net.minecraft.world.entity.EntitySpawnReason.EVENT);
                    v.snapTo(p.getX() + (i == 0 ? 2.0 : -3.0), p.getY(), p.getZ() + 1.5, 0.0F, 0.0F);
                    v.setNoAi(true);
                    // безымянных с дороги уводит ограда
                    v.setCustomName(net.minecraft.network.chat.Component.literal("Сосед Гриша"));
                    p.level().addFreshEntity(v);
                }
            });
            this.ctx.waitTicks(4);
            int n = k;
            this.run(p -> com.mavmavcat.domkredit.law.Order.debugRest());
            this.run(p -> {
                net.minecraft.world.entity.npc.villager.Villager v = p.level().getEntitiesOfClass(net.minecraft.world.entity.npc.villager.Villager.class, p.getBoundingBox().inflate(6.0)).get(0);
                BlockPos at = p.blockPosition().offset(1, 0, 0);
                net.minecraft.world.phys.BlockHitResult hit = new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(at), net.minecraft.core.Direction.UP, at, false);
                net.minecraft.world.InteractionHand hand = net.minecraft.world.InteractionHand.MAIN_HAND;
                switch (n) {
                    case 0 -> v.hurtServer(p.level(), p.level().damageSources().playerAttack(p), 1000.0F);
                    case 1 -> {
                        p.level().setBlockAndUpdate(at, net.minecraft.world.level.block.Blocks.OAK_PLANKS.defaultBlockState());
                        p.setItemInHand(hand, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.FLINT_AND_STEEL));
                        LawService.onUseBlock(p, p.level(), hand, hit);
                    }
                    case 2 -> {
                        LawService.onAttackEntity(p, p.level(), hand, v, null);
                        LOG.info("DKM-NEWS после первого удара: «{}»", this.rec(p).wanted);
                        LawService.onAttackEntity(p, p.level(), hand, v, null);
                    }
                    case 3 -> {
                        p.setItemInHand(hand, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LAVA_BUCKET));
                        LawService.onUseBlock(p, p.level(), hand, hit);
                    }
                    case 4 -> {
                        net.minecraft.world.entity.item.PrimedTnt t = new net.minecraft.world.entity.item.PrimedTnt(p.level(), p.getX() + 5.0, p.getY(), p.getZ() + 5.0, p);
                        t.setFuse(30);
                        p.level().addFreshEntity(t);
                        p.setHealth(p.getMaxHealth());
                        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.RESISTANCE, 200, 4));
                    }
                    default -> {
                        p.setItemInHand(hand, net.minecraft.world.item.ItemStack.EMPTY);
                        net.minecraft.world.entity.vehicle.boat.Boat b = net.minecraft.world.entity.EntityType.OAK_BOAT.create(p.level(), net.minecraft.world.entity.EntitySpawnReason.EVENT);
                        // встречаемся у фонтана, а тонущая лодка сама высаживает всех через три секунды: ставим помост
                        for (BlockPos q : BlockPos.betweenClosed(p.blockPosition().offset(-2, 3, -2), p.blockPosition().offset(2, 3, 2))) {
                            p.level().setBlockAndUpdate(q, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
                        }

                        b.snapTo(p.getX(), p.getBlockY() + 4.0, p.getZ(), 0.0F, 0.0F);
                        p.level().addFreshEntity(b);
                        p.startRiding(b, true, true);
                        v.startRiding(b, true, true);
                    }
                }
            });
            String[] want = {Crime.MURDER, Crime.ARSON, Crime.ASSAULT, Crime.LAVA, Crime.STREET, Crime.KIDNAP};
            this.until("дело «" + want[k] + "»", k == 5 ? 1100 : 160, () -> this.on(p -> this.rec(p).wanted.equals(want[n]) || this.rec(p).charge.equals(want[n])));
            LOG.info("DKM-NEWS дело: «{}»", this.<String>on(p -> this.rec(p).wanted));
        }

        // без свидетелей: следствие находит само; президента после трёх тяжких снимают и ищут, как всех
        for (int k = 0; k < 2; k++) {
            this.clean();
            this.street();
            this.sp.getServer().runCommand("kill @e[type=minecraft:villager]");
            this.ctx.waitTicks(30);
            int n = k;
            this.run(p -> {
                com.mavmavcat.domkredit.law.Order.debugRest();
                if (n == 1) {
                    LOG.info("DKM-NEWS президент: {}", com.mavmavcat.domkredit.law.President.command(p, 1));
                }

                for (int i = 0; i < (n == 0 ? 1 : 3); i++) {
                    net.minecraft.world.entity.npc.villager.Villager v = net.minecraft.world.entity.EntityType.VILLAGER.create(p.level(), net.minecraft.world.entity.EntitySpawnReason.EVENT);
                    v.snapTo(p.getX() + 2.0, p.getY(), p.getZ() + 1.5, 0.0F, 0.0F);
                    p.level().addFreshEntity(v);
                    v.hurtServer(p.level(), p.level().damageSources().playerAttack(p), 1000.0F);
                }
            });
            LOG.info("DKM-NEWS сразу: «{}», следов {}", this.<String>on(p -> this.rec(p).wanted), com.mavmavcat.domkredit.law.Order.debugTraces());
            this.until(k == 0 ? "убийство без свидетелей раскрыто" : "президента сняли и ищут", 640, () -> this.on(p -> !com.mavmavcat.domkredit.law.President.is(p) && (this.rec(p).wanted.equals(Crime.MURDER) || this.rec(p).charge.equals(Crime.MURDER))));
        }

        this.clean();
        this.sp.getServer().runCommand("kill @e[type=minecraft:villager]");
    }

    /** Поймали на крыше, на заборе и в воде: стаскивают на ровное и только там крутят. */
    private void climb() {
        String[] what = {"крыша", "забор", "вода", "фонтан"};
        for (int i = 0; i < what.length; i++) {
            this.clean();
            this.street();
            BlockPos c = this.on(p -> {
                BlockPos q = p.blockPosition().offset(9, 0, 9);
                return new BlockPos(q.getX(), p.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, q.getX(), q.getZ()), q.getZ());
            });
            String at = c.getX() + " " + c.getY() + " " + c.getZ();
            String box = (c.getX() - 8) + " " + c.getY() + " " + (c.getZ() - 8) + " " + (c.getX() + 8) + " " + (c.getY() + 9) + " " + (c.getZ() + 8);
            this.sp.getServer().runCommand("fill " + box + " minecraft:air");
            this.sp.getServer().runCommand("fill " + (c.getX() - 8) + " " + (c.getY() - 1) + " " + (c.getZ() - 8) + " " + (c.getX() + 8) + " " + (c.getY() - 1) + " " + (c.getZ() + 8) + " minecraft:stone");
            double up = 1.0;
            if (i == 0) {
                this.sp.getServer().runCommand("fill " + (c.getX() - 2) + " " + c.getY() + " " + (c.getZ() - 2) + " " + (c.getX() + 2) + " " + (c.getY() + 4) + " " + (c.getZ() + 2) + " minecraft:bricks");
                up = 5.0;
            } else if (i == 1) {
                this.sp.getServer().runCommand("setblock " + at + " minecraft:oak_fence");
                up = 1.5;
            } else if (i == 3) {
                this.sp.getServer().runCommand("fill " + (c.getX() - 1) + " " + c.getY() + " " + (c.getZ() - 1) + " " + (c.getX() + 1) + " " + c.getY() + " " + (c.getZ() + 1) + " minecraft:stone_bricks");
                this.sp.getServer().runCommand("setblock " + at + " minecraft:water");
                up = 0.1;
            } else {
                this.sp.getServer().runCommand("fill " + (c.getX() - 2) + " " + (c.getY() - 3) + " " + (c.getZ() - 2) + " " + (c.getX() + 2) + " " + (c.getY() - 1) + " " + (c.getZ() + 2) + " minecraft:water");
                up = -0.6;
            }

            this.sp.getServer().runCommand(String.format(java.util.Locale.ROOT, "tp @p %.1f %.2f %.1f", c.getX() + 0.5, c.getY() + up, c.getZ() + 0.5));
            this.ctx.waitTicks(20);
            this.run(p -> Probe.now(p));
            this.until(what[i] + ": стащили и скрутили", 900, () -> this.on(p -> Probe.mode(p) == com.mavmavcat.domkredit.entity.EscortEntity.DOWN), true, null);
            double y = this.on(p -> p.getY());
            this.check(what[i] + ": лежит на земле: " + y + " при земле " + c.getY(), Math.abs(y - c.getY()) < 1.3);
            this.watched(what[i]);
        }

        this.clean();
    }

    /** Соседи видят, как крутят: здороваются, глазеют, снимают, а потом встречают с отсидки. */
    private void neighbours() {
        this.clean();
        this.street();
        this.time(3000);
        this.run(p -> Probe.neighbours(p, 5));
        int was = this.sp.getServer().computeOnServer(s -> Probe.said());
        for (int i = 0; i < 20; i++) {
            this.ctx.waitTicks(10);
            if (i == 8) {
                this.snap("соседи");
            }
        }

        LOG.info("DKM-NEWS соседи: {}", this.<String>on(p -> Probe.around(p, 16)));
        this.check("соседи здороваются: " + (this.sp.getServer().computeOnServer(s -> Probe.said()) - was), this.sp.getServer().computeOnServer(s -> Probe.said()) > was);
        this.run(p -> {
            Probe.grab(1);
            LawService.debugWanted(p, Crime.BREAKING, 4, 6);
        });
        if (this.until("взяли при соседях", 2600, () -> this.on(LawService::jailed), true, null)) {
            int most = 0;
            was = this.sp.getServer().computeOnServer(s -> Probe.said());
            for (int i = 0; i < 26; i++) {
                this.ctx.waitTicks(8);
                most = Math.max(most, this.on(Probe::gaping));
                if (i % 4 == 2) {
                    this.snap("глазеют");
                    LOG.info("DKM-NEWS глазеют: {}", this.<String>on(p -> Probe.around(p, 16)));
                }
            }

            this.check("обернулись: " + most, most >= 3);
            this.check("обсуждают: " + (this.sp.getServer().computeOnServer(s -> Probe.said()) - was), this.sp.getServer().computeOnServer(s -> Probe.said()) > was);
        }

        this.run(p -> Probe.grab(-1));
        this.clean();
        this.street();
        this.run(p -> {
            Probe.back(p);
            Probe.neighbours(p, 3);
        });
        this.ctx.waitTicks(90);
        this.snap("с возвращением");
        LOG.info("DKM-NEWS вернулся: {}", this.<String>on(p -> Probe.around(p, 16)));
        this.run(p -> Probe.neighbours(p, 0));
    }

    /** Тревога, пока сидит в изоляторе и в камере на сутки. */
    private void cellar() {
        for (int k = 0; k < 2; k++) {
            boolean held = k == 0;
            this.clean();
            this.street();
            this.run(p -> {
                LawService.debugWanted(p, Crime.BREAKING, 3, 12);
                Probe.met(p);
            });
            if (!this.until("в камере", 6500, () -> this.on(p -> this.rec(p).stage == LawData.Record.HELD) && !this.on(Custody::debugBusy))) {
                return;
            }

            if (!held) {
                this.run(p -> {
                    this.rec(p).stage = LawData.Record.JAIL;
                    this.rec(p).jailLeft = 600;
                });
            }

            this.ctx.waitTicks(40);
            this.snap("камера");
            this.run(p -> Life.debugWar(true, -1));
            this.until("прибежали и вытащили", 900, () -> this.on(p -> Probe.mode(p) == 28), true, null);
            this.until("в подвале участка", 900, () -> this.on(p -> Probe.mode(p) == 6), true, null);
            this.ctx.waitTicks(260);
            this.snap("ждут отбоя");
            for (int i = 0; i < 60 && !this.menu(); i++) {
                this.ctx.waitTicks(5);
            }

            this.snap("чай");
            LOG.info("DKM-NEWS в подвале выбрал: {}", this.press(""));
            this.run(p -> Life.debugWar(false, -1));
            this.until("обратно в камеру", 1600, () -> !this.on(Custody::debugBusy), true, null);
            int st = this.on(p -> this.rec(p).stage);
            this.check("сидит дальше: стадия " + st, st == (held ? LawData.Record.HELD : LawData.Record.JAIL) || held && st == LawData.Record.ASKED);
        }
    }

    // ------------------------------------------------------------------ Штайнбург

    private Vec3 square;

    private void abroad() {
        boolean planned = false;
        for (int i = 0; i < 300 && !planned; i++) {
            this.ctx.waitTicks(40);
            planned = this.sp.getServer().computeOnServer(s -> RailNet.get(s).planned && RailService.line() != null);
        }

        this.check("электричка спроектирована", planned);
        if (!planned) {
            return;
        }

        this.square = this.sp.getServer().computeOnServer(s -> CityLife.point(0.0, 70.0, 0.0));
        int built = this.sp.getServer().computeOnServer(s -> RailService.debugBuildAround(s, (int)this.square.x, (int)this.square.z, 7));
        LOG.info("DKM-NEWS Штайнбург: построено чанков {}, площадь {}", built, this.square);
        this.sp.getServer().runCommand("gamerule keep_inventory true");
        this.camera(CameraType.THIRD_PERSON_FRONT);
        this.toCity();
        this.check("за границей", this.on(p -> Country.away(p)) && this.on(p -> CityLife.inCity(p)));
        this.part("город", this::town);
        this.part("прячется", this::hides);
        this.part("выдача", this::extradited);
        this.part("убежище", this::asylum);
        this.part("взятка", this::bribe);
        this.part("дверь", this::door);
        this.part("прохожий", this::citizen);
        this.part("стойка", this::desk);
        this.part("война", this::wartime);
        this.part("президент", this::president);
        this.part("держава", this::power);
        this.part("небо", this::sky);
        this.part("граница", this::border);
        this.part("штампа", this::sneak);
    }

    /** Живой город: у каждого своё занятие, двое рядом болтают, продавцы зазывают. */
    private void town() {
        double[][] at = {{0.0, 168.0, 3200}, {0.0, 170.0, 12900}, {0.0, 60.0, 13600}, {0.0, 30.0, 13800}};
        for (double[] a : at) {
            this.time((int)a[2]);
            Vec3 v = this.sp.getServer().computeOnServer(s -> CityLife.point(a[0], a[1], 0.0));
            this.sp.getServer().runCommand(String.format(java.util.Locale.ROOT, "tp @p %.1f %.1f %.1f", v.x, v.y + 1.0, v.z));
            int was = this.sp.getServer().computeOnServer(s -> Probe.said());
            java.util.Set<Integer> acts = new java.util.TreeSet<>();
            int people = 0;
            for (int i = 0; i < 45; i++) {
                this.ctx.waitTicks(20);
                java.util.List<Integer> l = this.on(p -> CityLife.debugActs(p, 40.0));
                acts.addAll(l);
                people = Math.max(people, l.size());
                if (i == 14 || i == 28 || i == 42) {
                    this.snap("город " + (int)a[1] + " в " + (int)a[2]);
                    LOG.info("DKM-NEWS город: {}", this.<String>on(p -> Probe.around(p, 14)));
                }
            }

            int said = this.sp.getServer().computeOnServer(s -> Probe.said()) - was;
            this.check("город " + (int)a[1] + " в " + (int)a[2] + ": людей " + people + ", занятий " + acts + ", реплик " + said, people >= 3 && acts.size() >= 4);
        }
    }

    private void toCity() {
        for (int i = 0; i < 80 && this.on(Custody::debugBusy); i++) {
            this.ctx.waitTicks(20);
        }

        this.sp.getServer().runCommand("gamemode spectator @p");
        this.run(p -> {
            LawService.debugFree(p);
            Travel.debugReset(p);
            Travel.debugGrant(p, 0);
            Travel.stamp(p, 1);
            p.teleportTo(this.square.x, this.square.y + 6.0, this.square.z);
        });
        this.ctx.waitTicks(120);
        this.run(p -> {
            // на мостовую, под открытым небом
            int y = p.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getBlockX(), p.getBlockZ());
            p.teleportTo(p.getX(), y, p.getZ());
            p.setHealth(p.getMaxHealth());
            p.getFoodData().setFoodLevel(20);
        });
        this.sp.getServer().runCommand("gamemode survival @p");
        this.sp.getServer().runCommand("time set 3000");
        this.ctx.waitTicks(40);
    }

    private String about() {
        return this.on(p -> "этап " + Abroad.debugStage(p) + " · " + Abroad.debugStatus(p));
    }

    private void hides() {
        this.toCity();
        this.run(p -> LawService.debugWanted(p, Crime.BREAKING, 3, 12));
        this.ctx.waitTicks(700);
        String s = this.about();
        this.snap("прячется");
        this.check("наш наряд за границу не едет: " + s, s.contains("· нет") && !this.on(LawService::jailed));
        this.check("запрос отправлен", this.on(Abroad::debugStage) == 1);
        this.run(p -> Abroad.debugHide(p, 20000));
        this.ctx.waitTicks(60);
        this.check("запрос приняли: " + this.about(), this.on(Abroad::debugStage) == 2);
        // бегать от вахмистров трижды — бумагу вернут
        int left = this.on(Abroad::debugLeft);
        this.run(p -> Abroad.debugHide(p, left - 200));
        this.ctx.waitTicks(20);
        this.check("ещё не списали: " + this.about(), this.on(LawService::wanted));
        this.run(p -> Abroad.debugHide(p, 400));
        this.ctx.waitTicks(60);
        this.snap("дело списано");
        this.check("срок давности вышел — дело списано", !this.on(LawService::wanted));
        // мелочь за границей не ищут
        this.run(p -> LawService.debugWanted(p, Crime.TRESPASS, 1, 0));
        this.ctx.waitTicks(80);
        this.check("мелочь: " + this.about(), this.on(Abroad::debugStage) == 3);
    }

    /** Вахмистры пришли; answer — что сказать в наручниках. Возвращает, чем кончилось. */
    private String taken(String what, String answer, String charge) {
        this.toCity();
        this.run(p -> {
            LawService.debugWanted(p, charge, 3, 12);
            for (int i = 0; i < 4; i++) {
                com.mavmavcat.domkredit.bank.BankService.give(p, new ItemStack(com.mavmavcat.domkredit.ModItems.TALER, 40));
            }

            Probe.sought(p, 3);
        });
        boolean came = false;
        for (int i = 0; i < 60 && !came; i++) {
            this.ctx.waitTicks(20);
            came = !this.on(p -> Abroad.debugStatus(p)).contains("· нет");
        }

        this.check(what + ": вахмистры пришли — " + this.about(), came);
        this.ctx.waitTicks(30);
        this.snap(what + ": идут");
        LOG.info("DKM-NEWS {}: рядом {}", what, this.<String>on(p -> Probe.around(p, 40)));
        boolean asks = false;
        for (int i = 0; i < 400 && !asks; i++) {
            this.ctx.waitTicks(5);
            asks = this.menu();
            if (i % 24 == 12) {
                this.snap(what + ": берут");
            }
        }

        this.check(what + ": дали сказать — " + this.state(), asks);
        this.snap(what + ": окно");
        LOG.info("DKM-NEWS {} ответ: {}", what, this.press(answer));
        this.until(what + ": развязка", 3600, () -> !this.on(Custody::debugBusy), true, null);
        boolean jailed = this.on(LawService::jailed);
        boolean away = this.on(p -> Country.away(p));
        LOG.info("DKM-NEWS {}: под стражей {}, за границей {}, {}", what, jailed, away, this.about());
        this.check(what + ": либо дома под стражей, либо отпустили там", jailed != away);
        return jailed ? "выдали" : "отпустили";
    }

    private void extradited() {
        String end = this.taken("выдача", "Молчать", Crime.BREAKING);
        this.check("промолчал — выдали", end.equals("выдали"));
        this.check("сопротивление записано, штамп дома", this.on(p -> this.rec(p).resisted >= 1 && !Travel.get(p.level().getServer()).of(p.getUUID()).abroad));
        this.check("в участке: стадия " + this.on(p -> this.rec(p).stage), this.on(p -> this.rec(p).stage >= LawData.Record.HELD));
    }

    private void asylum() {
        java.util.Set<String> ends = new java.util.TreeSet<>();
        for (int i = 0; i < 5 && ends.size() < 2; i++) {
            ends.add(this.taken("убежище " + i, "убежища", Crime.BREAKING));
            if (ends.contains("отпустили") && i > 1) {
                break;
            }
        }

        LOG.info("DKM-NEWS убежище кончалось: {}", ends);
    }

    private void bribe() {
        java.util.Set<String> ends = new java.util.TreeSet<>();
        for (int i = 0; i < 4 && ends.size() < 2; i++) {
            ends.add(this.taken("взятка " + i, "договоримся", Crime.BREAKING));
        }

        LOG.info("DKM-NEWS взятка кончалась: {}", ends);
    }

    /** Свой дом в Штайнбурге: дважды стучат, потом приходят с ордером. */
    private void door() {
        this.toCity();
        this.run(p -> {
            Travel.debugGrant(p, 1);
            for (int k = 0; k < 22; k++) {
                com.mavmavcat.domkredit.bank.BankService.give(p, new ItemStack(com.mavmavcat.domkredit.ModItems.TALER, 64));
            }

            Vec3 hall = com.mavmavcat.domkredit.rail.Eldaria.debugClerk();
            p.teleportTo(hall.x, hall.y, hall.z);
        });
        this.ctx.waitTicks(100);
        int house = this.sp.getServer().computeOnServer(s -> com.mavmavcat.domkredit.rail.CityBuilder.forSaleIds()[0]);
        String bought = this.on(p -> CityLife.clerk(p, 1, house));
        this.check("дом куплен (" + bought + ")", bought == null);
        if (bought != null) {
            return;
        }

        Vec3 in = this.on(p -> CityLife.debugHomeInside(p));
        this.run(p -> p.teleportTo(in.x, in.y, in.z));
        this.ctx.waitTicks(100);
        this.check("дома", this.on(p -> CityLife.atHome(p, 0)));
        this.run(p -> {
            LawService.debugWanted(p, Crime.BREAKING, 3, 12);
            Probe.sought(p, 0);
        });
        this.ctx.waitTicks(60);
        String s = this.about();
        this.check("первый раз только стучат: " + s, s.contains("· нет"));
        this.snap("стучат");
        this.run(p -> Probe.sought(p, 1));
        this.ctx.waitTicks(40);
        this.check("второй раз — тоже", this.about().contains("· нет"));
        this.run(p -> Probe.sought(p, 2));
        boolean came = false;
        for (int i = 0; i < 60 && !came; i++) {
            this.ctx.waitTicks(20);
            came = !this.about().contains("· нет");
        }

        this.check("третий раз — с ордером: " + this.about(), came);
        this.ctx.waitTicks(100);
        this.snap("с ордером");
        LOG.info("DKM-NEWS с ордером: {}", this.<String>on(p -> Probe.around(p, 40)));
        boolean asks = false;
        for (int i = 0; i < 300 && !asks; i++) {
            this.ctx.waitTicks(5);
            asks = this.menu();
        }

        this.check("вошли в дом и взяли: " + this.state(), asks || this.on(Custody::debugBusy));
        this.press("Молчать");
        this.until("из дома — домой", 3600, () -> !this.on(Custody::debugBusy), true, null);
    }

    private void citizen() {
        this.toCity();
        for (int i = 0; i < 30 && this.on(p -> p.level().getEntitiesOfClass(com.mavmavcat.domkredit.rail.CityNpcEntity.class, p.getBoundingBox().inflate(40.0)).isEmpty()); i++) {
            this.ctx.waitTicks(20);
        }

        String who = this.on(Probe::hitCitizen);
        this.ctx.waitTicks(30);
        this.check("первый удар по «" + who + "» — только крик", !this.on(Custody::debugBusy) && this.on(p -> Country.away(p)));
        this.on(Probe::hitCitizen);
        this.ctx.waitTicks(20);
        this.check("второй — полиция: " + this.state(), this.on(Custody::debugBusy));
        this.until("высылка", 2400, () -> !this.on(Custody::debugBusy), true, null);
        this.check("дома, на свободе, въезд закрыт", !this.on(p -> Country.away(p)) && !this.on(LawService::jailed) && this.on(p -> Travel.canEnter(p)) != null);
    }

    /** Показал паспорт в обменнике, а на него листовка: служащий звонит, и скоро приходят. */
    private void desk() {
        this.toCity();
        this.run(p -> {
            LawService.debugWanted(p, Crime.BREAKING, 2, 10);
            for (int k = 0; k < 4; k++) {
                com.mavmavcat.domkredit.bank.BankService.give(p, new ItemStack(com.mavmavcat.domkredit.ModItems.TALER, 40));
            }

            Vec3 at = CityLife.debugPost(1000, 2.0);
            p.teleportTo(at.x, at.y, at.z);
        });
        this.time(3000);
        this.ctx.waitTicks(60);
        // приезд за границу уже отмечен — теперь вешаем листовку, но наряд ещё не едет
        this.run(p -> Probe.sought(p, -1));
        this.ctx.waitTicks(60);
        this.check("пока не узнали — никто не едет: " + this.about(), this.about().contains("· нет") && !this.on(Custody::debugBusy));
        String said = "";
        for (int i = 0; i < 20 && !said.contains("«"); i++) {
            String why = this.on(p -> CityLife.exchange(p, 1, true));
            this.ctx.waitTicks(4);
            said = this.on(p -> Probe.around(p, 5));
            if (i == 0) {
                LOG.info("DKM-NEWS обменник: {} / {}", why, said);
            }
        }

        this.snap("за стойкой");
        this.check("служащий узнал: " + said, said.contains("«"));
        this.check("есть время уйти", this.about().contains("· нет"));
        this.until("за ним пришли", 1300, () -> !this.about().contains("· нет") || this.on(Custody::debugBusy), true, null);
    }

    private void wartime() {
        // запрос принят, но началась война — искать перестали; мир — амнистия
        this.toCity();
        this.run(p -> {
            LawService.debugWanted(p, Crime.BREAKING, 2, 10);
            Probe.sought(p, 3);
        });
        this.sp.getServer().runCommand("war start");
        this.ctx.waitTicks(100);
        LOG.info("DKM-NEWS война, фаза {}: {}", this.<Integer>on(p -> com.mavmavcat.domkredit.war.WarService.phase(p.level().getServer())), this.about());
        this.snap("война");
        this.check("на войне запрос заморожен", this.on(p -> Abroad.debugStatus(p)).contains("заморожен") && this.on(p -> Abroad.debugStatus(p)).contains("· нет"));
        int left = this.on(Abroad::debugLeft);
        this.ctx.waitTicks(40);
        this.sp.getServer().runCommand("war stop");
        this.ctx.waitTicks(80);
        LOG.info("DKM-NEWS мир: осталось было {}, {}", left, this.about());
        this.snap("мир");
        this.check("мир — амнистия по лёгкому делу", !this.on(LawService::wanted));
        // тяжёлое дело мир не прощает
        this.run(p -> LawService.debugWanted(p, Crime.BLAST, 3, 60));
        this.sp.getServer().runCommand("war start");
        this.ctx.waitTicks(80);
        this.sp.getServer().runCommand("war stop");
        this.ctx.waitTicks(80);
        this.check("тяжёлое дело осталось: " + this.about(), this.on(LawService::wanted));
    }

    private String pr(String page, String text) {
        String s = this.on(p -> Office.debugPress(p, page, text));
        LOG.info("DKM-NEWS кабинет «{}» → «{}»: {}", page, text, s);
        return s;
    }

    /** Смотреть сцену президента до конца и отвечать на вопросы вариантом answer. */
    private boolean show(String what, int limit, int answer, Runnable each) {
        String was = "";
        int asked = 0;
        for (int i = 0; i < limit; i += 10) {
            this.ctx.waitTicks(10);
            String now = this.<String>on(Custody::debugStep).replaceAll("[0-9]+", "#");
            boolean ask = this.on(Office::debugAsked);
            if (i % 120 == 60) {
                this.run(Probe::face);
                this.ctx.waitTicks(3);
            }

            if (!now.equals(was) && !now.contains("слова") || ask || i % 120 == 0) {
                was = now;
                this.snap(what + ": " + now + (ask ? " — вопрос" : ""));
            }

            if (ask) {
                LOG.info("DKM-NEWS {} ответ: {}", what, this.<String>on(p -> Office.debugAsk(p, answer)));
                asked++;
            }

            if (each != null) {
                each.run();
            }

            if (i > 40 && !this.on(Custody::debugBusy)) {
                LOG.info("DKM-NEWS {} кончилось за {}, вопросов {}: {}", what, i, asked, this.<String>on(p -> President.debug(p.level().getServer())));
                return true;
            }
        }

        LOG.info("DKM-NEWS {} не кончилось: {}", what, this.<String>on(Custody::debugStep));
        return false;
    }

    private void shut() {
        this.ctx.runOnClient(mc -> mc.setScreen(null));
        this.ctx.waitTicks(3);
    }

    private void stop() {
        for (int i = 0; i < 20 && this.on(Custody::debugBusy); i++) {
            this.run(Probe::stop);
            this.ctx.waitTicks(5);
        }
    }

    /** Президент Кредитограда: кабинет, люди в Штайнбурге, кафе, пуск, встреча, рыбалка, выборы. */
    /** Кабинет 1.33: каждая кнопка каждой страницы, парад, приём, памятник и неприкосновенность за границей. */
    private void power() {
        this.toCity();
        this.run(p -> Travel.debugOver(p, 12));
        LOG.info("DKM-NEWS до должности: {}", this.<String>on(Travel::debugStay));
        LOG.info("DKM-NEWS {}", this.<String>on(p -> President.command(p, 1)));
        this.ctx.waitTicks(30);
        this.run(p -> Travel.debugOver(p, 12));
        this.check("президента не высылают: " + this.<String>on(Travel::debugStay), !this.on(Travel::police));
        this.run(p -> Travel.detain(p, "проверка", 2));
        this.ctx.waitTicks(40);
        this.check("и не задерживают", !this.on(Custody::debugBusy) && this.on(p -> com.mavmavcat.domkredit.rail.Country.away(p)));
        this.check("въезд открыт: " + this.<String>on(Travel::canEnter), this.on(p -> Travel.canEnter(p) == null));
        this.run(p -> President.debugSet(p.level().getServer(), 70, 6000, 80));
        for (String page : new String[]{"государство", "папки", "парламент", "министры", "пост0", "пост3", "разведка", "народ", "референдум", "помилование", "рубильник", "подарок", "интервью", "адреса", "сосед"}) {
            int n = this.on(p -> Office.debugPage(p, page));
            this.ctx.waitTicks(5);
            this.check("страница «" + page + "»: кнопок " + n, n > 1 && this.menu());
            this.snap("кабинет «" + page + "»");
        }

        this.shut();
        String[][] press = {
            {"папки", ""}, {"папки", ""}, {"папки", ""}, {"парламент", "Кексы"}, {"парламент", "Кексы"}, {"парламент", "Бесплатный"}, {"пост0", "Назначить"}, {"пост1", "Назначить"}, {"пост1", "Уволить"},
            {"разведка", "складах"}, {"разведка", "Ложные"}, {"разведка", "переговоры"}, {"референдум", "кота"}, {"помилование", "Лёха"}, {"рубильник", "тучи"}, {"рубильник", "Дождь"}, {"рубильник", "Свет"}, {"рубильник", "бригады"},
            {"подарок", "Кот"}, {"интервью", ""}, {"интервью", ""}, {"интервью", ""}, {"сосед", "Ярмарка"}, {"сосед", "Большой"}
        };
        for (String[] a : press) {
            String got = this.on(p -> Office.debugPress(p, a[0], a[1]));
            boolean law = a[1].equals("Бесплатный");
            this.check("«" + a[0] + "» → «" + a[1] + "»: " + got, !got.startsWith("нет кнопки") && (law || !got.startsWith("кнопка выключена")));
        }

        this.run(p -> President.debugDay(p.level().getServer()));
        this.ctx.waitTicks(30);
        LOG.info("DKM-NEWS утро: {}", this.<String>on(p -> President.debug(p.level().getServer())));
        // дома: парад, приём и памятник на ровном месте
        // наблюдателем: иначе летит вниз и копит высоту падения
        this.sp.getServer().runCommand("gamemode spectator @p");
        this.sp.getServer().runCommand("tp @p 3000 200 3000");
        this.ctx.waitTicks(40);
        // новая местность ещё рождается: без этого площадка не встанет и президент упадёт
        this.run(p -> {
            for (int cx = 2970 >> 4; cx <= 3030 >> 4; cx++) {
                for (int cz = 2970 >> 4; cz <= 3030 >> 4; cz++) {
                    p.level().getChunk(cx, cz);
                }
            }
        });
        this.ctx.waitTicks(100);
        this.sp.getServer().runCommand("fill 2976 150 2976 3024 150 3024 minecraft:grass_block");
        this.sp.getServer().runCommand("fill 2976 151 2976 3024 158 3024 minecraft:air");
        // сначала на землю, потом в тело: иначе падает с двухсот блоков
        this.sp.getServer().runCommand("tp @p 3000.5 151 3000.5 0 5");
        this.ctx.waitTicks(20);
        this.sp.getServer().runCommand("gamemode survival @p");
        this.time(5000);
        this.camera(CameraType.THIRD_PERSON_BACK);
        this.ctx.waitTicks(60);
        this.check("президент стоит на площади", this.on(p -> p.isAlive() && Math.abs(p.getY() - 151.0) < 0.6));
        this.run(p -> President.debugSet(p.level().getServer(), 70, 6000, 80));
        this.check("памятник: " + this.<String>on(p -> Office.debugPress(p, "народ", "Памятник")), this.on(p -> !p.level().getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class, p.getBoundingBox().inflate(6.0)).isEmpty()));
        this.ctx.waitTicks(10);
        this.snap("памятник");
        this.sp.getServer().runCommand("tp @p 3000.5 151 3010.5 0 5");
        this.ctx.waitTicks(20);
        LOG.info("DKM-NEWS парад: {}", this.<String>on(p -> Office.debugPress(p, "народ", "Парад")));
        this.ctx.waitTicks(6);
        this.check("парад идёт", this.on(Custody::debugBusy));
        int[] shot = {0};
        this.until("парад прошёл", 900, () -> !this.on(Custody::debugBusy), true, () -> {
            if (++shot[0] % 30 == 0) {
                this.snap("парад " + shot[0]);
            }
        });
        for (String who : new String[]{"Приём граждан", "посла"}) {
            LOG.info("DKM-NEWS приём: {}", this.<String>on(p -> Office.debugPress(p, "народ", who)));
            this.ctx.waitTicks(6);
            this.check("«" + who + "» начался", this.on(Custody::debugBusy));
            this.until("«" + who + "» окончен", 3600, () -> !this.on(Custody::debugBusy), true, () -> {
                if (this.menu()) {
                    this.snap("приём");
                    this.press("");
                }
            });
        }

        LOG.info("DKM-NEWS {}", this.<String>on(p -> President.command(p, 2)));
        this.ctx.waitTicks(20);
        this.check("законы ушли вместе с президентом", !President.freeRide());
    }

    /** Сутки войны при генштабе, который отвечает сам: бой в небе обязан кончаться, а запас — таять. */
    private void sky() {
        this.toCity();
        this.run(p -> President.command(p, 1));
        com.mavmavcat.domkredit.war.WarService.alone = true;
        LOG.info("DKM-NEWS {}", this.<String>on(p -> com.mavmavcat.domkredit.war.WarService.debugWar(p.level().getServer())));
        this.sp.getServer().runCommand("gamemode spectator @p");
        this.time(1000);
        this.sp.getServer().runCommand("gamerule advance_time true");
        long[] on = {0L, 0L};
        long[] most = {0L, 0L};
        long all = 0L;
        int n = 0;
        int alarms = 0;
        for (int i = 0; i < 1200; i++) {
            this.ctx.waitTicks(20);
            n++;
            boolean any = false;
            for (int s = 0; s < 2; s++) {
                int k = s;
                boolean a = this.sp.getServer().computeOnServer(q -> com.mavmavcat.domkredit.war.WarService.alert(k == 1));
                alarms += a && on[s] == 0L ? 1 : 0;
                on[s] = a ? on[s] + 20L : 0L;
                most[s] = Math.max(most[s], on[s]);
                any |= a;
            }

            all += any ? 1L : 0L;
            if (i % 150 == 149) {
                LOG.info("DKM-NEWS небо, такт {}: {}", i * 20, this.<String>on(p -> com.mavmavcat.domkredit.war.WarService.debugPower(p.level().getServer())));
            }
        }

        this.sp.getServer().runCommand("gamerule advance_time false");
        com.mavmavcat.domkredit.war.WarService.alone = false;
        this.check("самая долгая тревога: дома " + most[0] / 20L + " с, у соседей " + most[1] / 20L + " с; под сиреной " + all * 100L / n + " % времени, тревог " + alarms, most[0] <= 7200L && most[1] <= 7200L && all * 100L / n < 75L && alarms > 0);
        this.run(p -> President.command(p, 2));
    }

    private void president() {
        this.toCity();
        LOG.info("DKM-NEWS {}", this.<String>on(p -> President.command(p, 1)));
        this.ctx.waitTicks(30);
        this.check("вступил в должность: " + this.<String>on(p -> President.debug(p.level().getServer())), this.on(President::is));
        this.snap("присяга");
        for (String page : new String[]{"", "книга", "сосед", "война", "цели", "оружие", "склад", "казна", "стройки", "указы", "кортеж", "пресса", "колония", "отставка"}) {
            int n = this.on(p -> Office.debugPage(p, page));
            this.ctx.waitTicks(6);
            boolean open = this.menu();
            this.check("страница «" + page + "»: кнопок " + n, n > 1 && open);
            this.snap("кабинет «" + page + "»");
        }

        this.shut();
        this.run(p -> President.debugSet(p.level().getServer(), 70, 3000, 70));
        this.time(3200);
        this.run(p -> {
            // туда, где днём гуляют
            Vec3 v = CityLife.point(0.0, 168.0, 0.0);
            p.teleportTo(v.x, v.y + 1.0, v.z);
        });
        this.ctx.waitTicks(100);
        for (int i = 0; i < 10; i++) {
            this.ctx.waitTicks(50);
            LOG.info("DKM-NEWS улица: {}", this.<String>on(p -> Probe.around(p, 12)));
            if (i % 2 == 0) {
                this.snap("узнают на улице");
            }
        }

        this.stop();
        this.camera(CameraType.THIRD_PERSON_BACK);
        for (int k = 0; k < 2; k++) {
            int nth = k;
            this.run(p -> President.debugSet(p.level().getServer(), 70, 3000, nth == 0 ? 70 : 5));
            boolean in = this.on(p -> {
                List<com.mavmavcat.domkredit.rail.CityFront.Cafe> l = com.mavmavcat.domkredit.rail.CityFront.cafes();
                List<Vec3> r = com.mavmavcat.domkredit.rail.CityFront.room(p.level().getServer().overworld(), l.get(Math.min(nth, l.size() - 1)).id());
                LOG.info("DKM-NEWS кафе {} из {}: мест {}", l.get(Math.min(nth, l.size() - 1)).name(), l.size(), r.size());
                if (!r.isEmpty()) {
                    p.teleportTo(p.level(), r.get(0).x, r.get(0).y, r.get(0).z, java.util.Set.of(), 0.0F, 5.0F, true);
                }

                return !r.isEmpty();
            });
            this.ctx.waitTicks(20);
            this.check("в кафе началась сцена: " + this.<String>on(Custody::debugStep), in && this.on(Custody::debugBusy));
            this.show("кафе " + (k == 0 ? "рады" : "не рады"), 700, k == 0 ? 0 : 1, null);
            LOG.info("DKM-NEWS в зале: {}", this.<String>on(p -> Probe.around(p, 12)));
            this.stop();
        }

        // война: цель и пуск
        com.mavmavcat.domkredit.war.WarService.alone = true;
        this.run(p -> President.debugSet(p.level().getServer(), 70, 3000, 70));
        String began = this.pr("война", "Объявить войну");
        if (!began.contains("объявлена")) {
            this.sp.getServer().runCommand("war start");
        }

        this.ctx.waitTicks(60);
        this.check("идёт война: " + this.<String>on(p -> com.mavmavcat.domkredit.war.General.status(p.level().getServer())), this.on(p -> com.mavmavcat.domkredit.war.General.phase(p.level().getServer())) == com.mavmavcat.domkredit.war.WarData.WAR);
        this.run(p -> Office.debugPage(p, "цели"));
        this.ctx.waitTicks(4);
        this.snap("карта целей");
        this.pr("цели", "Энергетика");
        this.run(p -> Office.debugPage(p, "цель"));
        this.ctx.waitTicks(4);
        this.snap("выбор цели");
        this.pr("цель", "");
        this.run(p -> Office.debugPage(p, "оружие"));
        this.ctx.waitTicks(4);
        this.snap("чем бить");
        int had = this.on(p -> President.debugAmmo(p.level().getServer())[2]);
        String shot = this.pr("оружие", "Крылатые");
        int left = this.on(p -> President.debugAmmo(p.level().getServer())[2]);
        this.check("пуск по выбранной цели: " + shot + " · " + had + " → " + left, shot.contains("Приказ принят") && left < had);
        this.shut();
        this.ctx.waitTicks(400);
        this.snap("после пуска");
        this.pr("война", "Кто отдаёт приказ");
        // встреча и рыбалка
        for (int kind = 0; kind < 2; kind++) {
            int k = kind;
            int[] at = this.on(p -> President.debugMeet(p, k));
            this.check((k == 0 ? "место встречи" : "озеро") + ": " + (at == null ? "нет" : at[0] + " " + at[1] + " " + at[2]), at != null);
            if (at == null) {
                continue;
            }

            this.sp.getServer().runCommand("gamemode spectator @p");
            this.sp.getServer().runCommand("tp @p " + (at[0] + 60) + " " + (at[1] + 20) + " " + at[2]);
            this.ctx.waitTicks(400);
            this.run(p -> {
                President.debugSet(p.level().getServer(), 70, 3000, 70);
                President.debugMeet(p, k);
                Vec3 v = President.debugSeat(p, false);
                p.teleportTo(p.level(), v.x, v.y, v.z, java.util.Set.of(), 0.0F, 5.0F, true);
            });
            this.sp.getServer().runCommand("gamemode survival @p");
            this.time(4000);
            this.run(p -> President.debugMeet(p, k));
            this.ctx.waitTicks(40);
            this.check((k == 0 ? "встреча" : "рыбалка") + " началась: " + this.<String>on(Custody::debugStep), this.on(Custody::debugBusy));
            boolean[] moved = new boolean[1];
            boolean done = this.show(k == 0 ? "встреча" : "рыбалка", 4200, 0, () -> {
                String step = this.on(Custody::debugStep);
                if (k == 1 && !moved[0] && step.contains("ждёт на мостках")) {
                    moved[0] = true;
                    this.run(p -> {
                        Vec3 v = President.debugSeat(p, true);
                        p.teleportTo(p.level(), v.x, v.y, v.z, java.util.Set.of(), p.getYRot(), 5.0F, true);
                    });
                } else if (step.contains("клюёт")) {
                    this.ctx.getInput().holdKeyFor(o -> o.keyJump, 3);
                }
            });
            this.check((k == 0 ? "встреча" : "рыбалка") + " дошла до конца: " + this.<String>on(p -> com.mavmavcat.domkredit.war.General.status(p.level().getServer())), done);
            this.stop();
        }

        this.sp.getServer().runCommand("war stop");
        this.ctx.waitTicks(40);
        Vec3 was = this.on(p -> p.position());
        this.pr("кортеж", "Кафе");
        this.ctx.waitTicks(160);
        Vec3 now = this.on(p -> p.position());
        this.check("кортеж довёз: " + was + " → " + now + ", охраны " + this.on(p -> President.debugGuards()), was.distanceTo(now) > 60.0 && this.on(p -> President.debugGuards()) == 2);
        this.snap("у кафе с охраной");
        this.stop();
        LOG.info("DKM-NEWS {}", this.<String>on(p -> President.command(p, 2)));
        this.check("ушёл с поста", !this.on(President::is));
        this.run(p -> President.debugVote(p, 5));
        this.ctx.waitTicks(50);
        this.check("с пятью процентами не выбирают", !this.on(President::is));
        this.run(p -> President.debugVote(p, 75));
        this.ctx.waitTicks(50);
        this.check("победил на выборах: " + this.<String>on(p -> President.debug(p.level().getServer())), this.on(President::is));
        com.mavmavcat.domkredit.war.WarService.alone = false;
        this.run(p -> President.command(p, 2));
        this.run(p -> Office.debugPage(p, ""));
        this.ctx.waitTicks(6);
        this.snap("условия кандидата");
        this.shut();
    }

    /** Президент приехал в колонию без предупреждения. */
    private void visit() {
        this.stop();
        this.run(p -> LawService.debugFree(p));
        this.time(3000);
        this.camera(CameraType.THIRD_PERSON_FRONT);
        this.run(p -> President.command(p, 1));
        this.run(p -> President.debugSet(p.level().getServer(), 60, 3000, 45));
        this.pr("кортеж", "Колония");
        this.ctx.waitTicks(90);
        this.check("у ворот, проверка началась: " + this.<String>on(Custody::debugStep), this.on(p -> Custody.debugStep(p).contains("визит")));
        boolean met = false;
        for (int i = 0; i < 40 && !met; i++) {
            this.ctx.waitTicks(15);
            met = this.<String>on(Custody::debugStep).contains("обход");
            if (i % 4 == 0) {
                this.snap("начальник бежит");
            }
        }

        this.check("начальник встретил: " + this.<String>on(p -> Probe.around(p, 6)), met);
        double[][] at = {{70.5, 27.0}, {71.0, 40.0}, {50.0, 40.0}, {88.0, 24.0}};
        String[] name = {"плац", "столовая", "барак", "цех"};
        for (int i = 0; i < at.length; i++) {
            this.go(at[i][0], 1.0, at[i][1], at[i][0], at[i][1] + 5.0);
            this.ctx.waitTicks(170);
            LOG.info("DKM-NEWS {}: {}", name[i], this.<String>on(p -> Probe.around(p, 9)));
            this.snap("обход: " + name[i]);
        }

        for (int who : new int[]{9, 10}) {
            this.beside(who, 2.0);
            this.run(p -> Probe.talk(p, who));
            this.ctx.waitTicks(6);
            String a = this.press("отойдите");
            this.ctx.waitTicks(6);
            String b = this.press("Как вам тут");
            this.ctx.waitTicks(8);
            this.snap("разговор с заключённым");
            String c = this.press(who == 9 ? "отопление" : "Кабаном");
            this.ctx.waitTicks(6);
            this.snap("исправить");
            LOG.info("DKM-NEWS заключённый {}: «{}», «{}», «{}», жалобы {}", who, a, b, c, this.on(p -> President.debugCare(p.level().getServer())));
            this.shut();
        }

        this.check("жалоба услышана и исправлена: " + this.on(p -> President.debugCare(p.level().getServer())), (this.on(p -> President.debugCare(p.level().getServer())) & 0x101) == 0x101);
        this.go(70.5, 1.0, 30.0, 70.5, 25.0);
        this.beside(0, 2.0);
        this.run(p -> Probe.talk(p, 0));
        this.ctx.waitTicks(6);
        this.snap("разговор с начальником");
        this.press("Построить");
        this.go(70.5, 1.0, 30.0, 70.5, 25.0);
        boolean spoke = false;
        for (int i = 0; i < 60 && !spoke; i++) {
            this.ctx.waitTicks(15);
            if (this.on(Office::debugAsked)) {
                this.snap("слово президента");
                LOG.info("DKM-NEWS слово: {}", this.<String>on(p -> Office.debugAsk(p, 2)));
                this.ctx.waitTicks(20);
                this.snap("люди рады");
                spoke = true;
            }
        }

        this.check("построились и выслушали", spoke);
        this.ctx.waitTicks(120);
        this.run(p -> {
            Vec3 v = Campus.debugAt(p.level().getServer(), 67.5, 1.0, -30.0);
            p.teleportTo(v.x, v.y + 2.0, v.z);
        });
        this.ctx.waitTicks(80);
        this.check("проверка окончена: " + this.<String>on(p -> President.debug(p.level().getServer())), !this.on(Custody::debugBusy));
        this.run(p -> President.command(p, 2));
    }

    /** Дома: пограничник узнал на выезде. */
    /** Въехал без штампа, едет домой; и розыск в поезде. */
    private void sneak() {
        this.clean();
        this.run(p -> {
            com.mavmavcat.domkredit.rail.Travel.Person tp = com.mavmavcat.domkredit.rail.Travel.get(p.level().getServer()).of(p.getUUID());
            tp.abroad = false;
            tp.sneak = 3;
            tp.banUntil = -1L;
        });
        int was = this.on(p -> com.mavmavcat.domkredit.bank.BankData.get(p.level().getServer()).fines(p.getUUID()));
        this.run(p -> com.mavmavcat.domkredit.rail.RailBorder.roadCheck(p, false));
        int now = this.on(p -> com.mavmavcat.domkredit.bank.BankData.get(p.level().getServer()).fines(p.getUUID()));
        this.ctx.waitTicks(10);
        this.snap("нет штампа");
        this.check("без штампа о въезде — штраф: " + was + " → " + now, now > was);
        this.run(p -> com.mavmavcat.domkredit.bank.BankData.get(p.level().getServer()).clearFines(p.getUUID(), com.mavmavcat.domkredit.bank.BankData.Fine.PAID));
        this.run(p -> {
            Vec3 v = Travel.homeStop();
            p.teleportTo(v.x, v.y, v.z);
        });
        boolean sat = false;
        for (int i = 0; i < 120 && !sat; i++) {
            this.ctx.waitTicks(20);
            sat = this.on(Probe::sit);
        }

        this.check("сел в поезд", sat);
        this.run(p -> LawService.debugWanted(p, Crime.BREAKING, 2, 4));
        this.ctx.waitTicks(400);
        this.check("за поездом не гонятся: " + this.<String>on(Custody::debugStep), this.on(p -> !Probe.patrol(p) && LawService.wanted(p)));
        this.snap("едет, наряда нет");
        this.clean();
    }

    private void border() {
        this.toCity();
        this.street();
        this.clean();
        this.run(p -> LawService.debugWanted(p, Crime.BLAST, 3, 60));
        String said = null;
        for (int i = 0; i < 12 && said == null; i++) {
            said = this.on(p -> Abroad.check(p, true));
        }

        String text = said;
        this.check("на паспортном контроле узнали: " + text, text != null);
        this.until("взяли у шлагбаума", 1600, () -> this.on(LawService::jailed), true, null);
        this.until("увезли", 2600, () -> !this.on(Custody::debugBusy), true, null);
    }
}

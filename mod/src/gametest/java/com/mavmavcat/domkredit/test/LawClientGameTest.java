package com.mavmavcat.domkredit.test;

import com.mavmavcat.domkredit.ModItems;
import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.house.BuildManager;
import com.mavmavcat.domkredit.house.HouseType;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import com.mavmavcat.domkredit.bank.Wallet;
import com.mavmavcat.domkredit.client.MenuScreen;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import com.mavmavcat.domkredit.grid.Plot;
import com.mavmavcat.domkredit.law.Campus;
import com.mavmavcat.domkredit.law.CampusPlan;
import com.mavmavcat.domkredit.law.Colony;
import com.mavmavcat.domkredit.law.Crime;
import com.mavmavcat.domkredit.law.Custody;
import com.mavmavcat.domkredit.law.LawData;
import com.mavmavcat.domkredit.law.LawService;
import com.mavmavcat.domkredit.law.Life;
import com.mavmavcat.domkredit.law.PoliceHouse;
import com.mavmavcat.domkredit.road.RoadNet;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Полный путь нарушителя: патруль, наручники, участок, допрос, суд, колония, побег (включается -Ddkm.lawTest). */
public class LawClientGameTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("DKM-LAW");
    private int failures;
    private TestSingleplayerContext sp;
    private ClientGameTestContext ctx;
    private int shot;
    private String last = "";

    private void check(String what, boolean ok) {
        if (ok) {
            LOG.info("DKM-LAW OK: {}", what);
        } else {
            this.failures++;
            LOG.error("DKM-LAW FAIL: {}", what);
        }
    }

    private <T> T on(Function<ServerPlayer, T> f) {
        return this.sp.getServer().computeOnServer((MinecraftServer s) -> f.apply(s.getPlayerList().getPlayers().get(0)));
    }

    private LawData.Record rec(ServerPlayer p) {
        return LawData.get(p.level().getServer()).record(p.getUUID());
    }

    private int wide = 854;

    private void snap(String name) {
        String file = String.format(Locale.ROOT, "law_%03d_%s", this.shot++, name.replaceAll("[^0-9A-Za-z]+", ""));
        this.ctx.takeScreenshot(TestScreenshotOptions.of(file).withSize(this.wide, this.wide * 9 / 16));
        LOG.info("DKM-LAW снимок {} {}", file, name);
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
        this.ctx.waitTicks(4);
        return ok;
    }

    /** Ждать условия; каждая смена шага — строка в журнал и снимок. */
    private boolean until(String what, int ticks, BooleanSupplier done) {
        for (int i = 0; i < ticks; i += 4) {
            this.ctx.waitTicks(4);
            String now = this.on(Custody::debugStep);
            if (!now.equals(this.last)) {
                this.last = now;
                LOG.info("DKM-LAW шаг: {} | {}", now, this.on(p -> Custody.debug(p) + " @ " + p.blockPosition().toShortString()));
                if (!now.endsWith("/—") && !now.endsWith("/")) {
                    this.snap(now.replaceAll("[^0-9а-яёА-ЯЁ]+", "_"));
                }
            } else if (i % 60 == 56) {
                LOG.info("DKM-LAW …{} | {}", now, this.on(p -> Custody.debug(p) + " @ " + p.blockPosition().toShortString()));
                this.snap("wait");
            }

            if (done.getAsBoolean()) {
                this.check(what + " (" + i + " тиков)", true);
                return true;
            }
        }

        this.check(what + " — не дождались за " + ticks + ": " + this.on(Custody::debug), false);
        return false;
    }

    private int stage() {
        return this.on(p -> this.rec(p).stage);
    }

    private boolean menu() {
        return this.ctx.computeOnClient(mc -> mc.screen instanceof MenuScreen);
    }

    private void use(int u, int y, int t) {
        this.on(p -> {
            LawData d = LawData.get(p.level().getServer());
            BlockPos at = new BlockPos(d.cx + u, d.cy + y, d.cz + t);
            LawService.onUseBlock(p, p.level(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
            return 0;
        });
        this.ctx.waitTicks(8);
    }

    private void go(double u, double t, float yaw, float pitch) {
        Vec3 v = this.on(p -> Campus.debugAt(p.level().getServer(), u, 1, t));
        this.sp.getServer().runCommand(String.format(Locale.ROOT, "tp @p %.2f %.2f %.2f %.1f %.1f", v.x, v.y, v.z, yaw, pitch));
        this.ctx.waitTicks(10);
    }

    private void time(int t) {
        // только вперёд: назад часы в колонии не ходят
        this.sp.getServer().runOnServer(s -> {
            long d = s.overworld().getDayTime();
            long to = d - Math.floorMod(d, 24000L) + t;
            s.overworld().setDayTime(to <= d ? to + 24000L : to);
        });
        this.ctx.waitTicks(44);
    }

    private void info(String what) {
        LOG.info("DKM-LAW колония: {} | {}", what, this.on(Colony::debug));
    }

    private void talk(int role, String name) {
        this.on(p -> {
            List<OfficerEntity> l = p.level().getEntitiesOfClass(OfficerEntity.class, p.getBoundingBox().inflate(name == null ? 9.0 : 60.0), o -> o.role() == role && (name == null || o.getName().getString().contains(name)));
            if (!l.isEmpty()) {
                if (name != null) {
                    // сосед ходит по делам — подойти к нему
                    Vec3 v = l.get(0).position();
                    p.teleportTo(v.x, v.y, v.z);
                }

                l.get(0).interact(p, InteractionHand.MAIN_HAND);
            }

            return l.size();
        });
        this.ctx.waitTicks(10);
    }

    @Override
    public void runTest(ClientGameTestContext ctx) {
        String mode = System.getProperty("dkm.lawTest");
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
            for (int i = 0; i < 160 && !ready; i++) {
                ctx.waitTicks(60);
                ready = world.getServer().computeOnServer(PoliceHouse::ready);
            }

            this.check("участок построен: " + world.getServer().computeOnServer(PoliceHouse::debugBuild), ready);
            if (!ready) {
                return;
            }

            if (mode.contains("campus")) {
                this.campus();
                return;
            }

            if (mode.contains("bank")) {
                this.bank();
                return;
            }

            if (mode.contains("halt")) {
                this.halt();
                LOG.info("DKM-LAW: ОШИБОК: {}", this.failures);
                return;
            }

            if (mode.contains("trial")) {
                this.wide = 1600;
                // сразу в суд: дело готово, следствие окончено
                world.getServer().runOnServer(Campus::want);
                boolean stands = false;
                for (int i = 0; i < 300 && !stands; i++) {
                    ctx.waitTicks(20);
                    stands = world.getServer().computeOnServer(Campus::ready);
                }

                world.getServer().runCommand("gamemode survival @p");
                this.on(p -> {
                    this.rec(p).returnPos = p.blockPosition().asLong();
                    this.rec(p).charge = com.mavmavcat.domkredit.law.Crime.BREAKING;
                    com.mavmavcat.domkredit.law.Court.debugTrial(p);
                    return 0;
                });
                this.trial();
                LOG.info("DKM-LAW: ОШИБОК: {}", this.failures);
                return;
            }

            if (mode.contains("dig")) {
                // сразу колония и ложка: без задержания и суда
                world.getServer().runOnServer(Campus::want);
                boolean stands = false;
                for (int i = 0; i < 300 && !stands; i++) {
                    ctx.waitTicks(20);
                    stands = world.getServer().computeOnServer(Campus::ready);
                }

                world.getServer().runCommand("gamemode survival @p");
                this.on(p -> {
                    this.rec(p).returnPos = p.blockPosition().asLong();
                    com.mavmavcat.domkredit.law.Watch.start();
                    Colony.debugAdmit(p, 60);
                    this.rec(p).spoon = true;
                    Life.debugRest(p, 99999);
                    return 0;
                });
                this.pack();
                this.until("сидел с полными карманами — обыскали", 900, () -> this.on(p -> this.rec(p).searched) && this.on(Life::debugIdle));
                LOG.info("DKM-LAW обыск: {}", this.<String>on(com.mavmavcat.domkredit.law.Search::debug));
                this.check("динамит забрали, хлеб оставили", this.on(p -> com.mavmavcat.domkredit.law.Search.debug(p).contains("при себе 0") && p.getInventory().countItem(net.minecraft.world.item.Items.BREAD) == 3));
                this.dig();
                this.watch("колония и побег");
                LOG.info("DKM-LAW: ОШИБОК: {}", this.failures);
                return;
            }

            this.crime(ready, mode);
            this.watch("весь путь");
        }

        LOG.info("DKM-LAW: ОШИБОК: {}", this.failures);
    }

    private void eye(double u, double y, double t, double lu, double ly, double lt, String name) {
        Vec3 a = this.on(p -> Campus.debugAt(p.level().getServer(), u, y, t));
        Vec3 b = this.on(p -> Campus.debugAt(p.level().getServer(), lu, ly, lt));
        Vec3 d = b.subtract(a.add(0.0, 1.6, 0.0));
        this.sp.getServer().runCommand(String.format(Locale.ROOT, "tp @p %.1f %.1f %.1f %.1f %.1f", a.x, a.y, a.z, Math.toDegrees(Math.atan2(-d.x, d.z)), Math.toDegrees(-Math.atan2(d.y, Math.hypot(d.x, d.z)))));
        this.ctx.waitTicks(30);
        this.snap(name);
    }

    /** Только здания: место, стройка, виды. */
    private void campus() {
        this.sp.getServer().runOnServer(Campus::want);
        boolean ok = this.sp.getServer().computeOnServer(Campus::ready);
        long t0 = System.currentTimeMillis();
        for (int i = 0; i < 300 && !ok; i++) {
            this.ctx.waitTicks(20);
            ok = this.sp.getServer().computeOnServer(Campus::ready);
        }

        this.check("суд и колония построены за " + (System.currentTimeMillis() - t0) / 1000 + " с: " + this.sp.getServer().computeOnServer(Campus::debug), ok);
        if (!ok) {
            return;
        }

        this.eye(50, 45, -30, 50, 0, 32, "all_north");
        this.ctx.waitTicks(200);
        this.eye(50, 45, -30, 50, 0, 32, "all_north");
        this.eye(110, 40, 80, 60, 0, 35, "all_south");
        this.eye(17, 4, -10, 17, 5, 12, "court_front");
        this.eye(17, 1.2, 13.5, 17, 2, 19, "court_hall");
        this.eye(17, 3, 21, 17, 3, 34, "court_room");
        this.eye(9, 3, 35, 21, 2, 28, "court_dock");
        this.eye(67, 3, 5, 67, 3, 12, "gate");
        this.eye(62, 5, 20, 80, 0, 32, "yard");
        this.eye(43, 2, 44, 52, 1, 36, "barrack");
        this.eye(64, 2, 36, 74, 1, 44, "canteen");
        this.eye(84, 2, 24, 95, 1, 22, "factory");
        this.eye(85.5, 1.5, 39, 92, 1, 36, "shizo");
        this.eye(56, 1.5, 51.5, 48, 1, 58, "library");
        this.eye(62, 5, 48, 74, 1, 57, "sport");
        this.eye(47, 1.5, 21, 48, 1, 16, "office");
        this.eye(54, 1.5, 21, 57, 1, 16, "medic");
        this.eye(84, 2, 56.5, 90, 1, 50, "laundry");
        this.eye(43, -3.2, 44, 52, -4.5, 36, "shelter");
        this.eye(58, 2.5, 47, 53, -1, 44.5, "stairs");
        this.eye(76, 2, 45, 66, 1, 36, "canteen2");
        this.eye(42, 14, 64, 80, 0, 26, "corner");
        LOG.info("DKM-LAW: ОШИБОК: {}", this.failures);
    }

    /** Дом банка: сигнализация, наряд, ремонт, взрыв. */
    private void bank() {
        this.sp.getServer().runCommand("gamemode creative @p");
        int id = this.on(p -> {
            Wallet.earn(p, 20000, "проверка");
            LOG.info("DKM-LAW " + BankService.buy(p, HouseType.byIndex(1), true, 0, 0, -1));
            List<BankData.OwnedHouse> l = BankData.get(p.level().getServer()).houses;
            return l.isEmpty() ? -1 : l.get(l.size() - 1).id;
        });
        int[] hub = this.on(p -> {
            RoadNet n = RoadNet.get(p.level().getServer());
            return new int[]{n.hubX, n.hubY, n.hubZ};
        });
        boolean placed = false;
        for (int i = 0; i < 40 && !placed; i++) {
            int x = hub[0] + (int)(Math.cos(i * 0.9) * (70 + i * 9));
            int z = hub[2] + (int)(Math.sin(i * 0.9) * (70 + i * 9));
            placed = this.on(p -> {
                p.level().getChunk(x >> 4, z >> 4);
                BlockPos g = new BlockPos(x, p.level().getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
                if (!p.level().getFluidState(g).isEmpty()) {
                    return false;
                }

                p.teleportTo(p.level(), x + 0.5, g.getY() + 1, z - 3.5, java.util.Set.of(), 0.0F, 0.0F, false);
                for (int k = 0; k < p.getInventory().getContainerSize(); k++) {
                    ItemStack it = p.getInventory().getItem(k);
                    if (it.is(ModItems.HOUSE_DEED)) {
                        p.getInventory().setItem(k, ItemStack.EMPTY);
                        p.setItemInHand(InteractionHand.MAIN_HAND, it);
                        UseOnContext c = new UseOnContext(p, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(g), Direction.UP, g, false));
                        it.useOn(c);
                        p.getMainHandItem().useOn(c);
                        break;
                    }
                }

                return BankData.get(p.level().getServer()).house(id).placed;
            });
            this.ctx.waitTicks(3);
        }

        this.check("дом стоит", placed);
        if (!placed) {
            return;
        }

        for (int i = 0; i < 150 && this.on(p -> BuildManager.isBuilding(id)); i++) {
            this.ctx.waitTicks(20);
        }

        this.on(p -> {
            BankData.get(p.level().getServer()).house(id).soldTo = "Изумрудный банк";
            BankData.get(p.level().getServer()).setDirty();
            return 0;
        });
        this.ctx.waitTicks(20);
        this.check("дом у банка: " + this.on(p -> LawService.debugHouse(p.level().getServer(), id)), this.on(p -> LawService.debugHouse(p.level().getServer(), id)).contains("bank=true"));
        BlockPos[] door = this.on(p -> LawService.debugDoor(p.level().getServer(), id));
        BlockPos out = door[1];
        Direction to = Direction.getApproximateNearest(Vec3.atLowerCornerOf(door[0].subtract(out)));
        BlockPos stand = out.relative(to.getOpposite(), 3);
        this.sp.getServer().runCommand(String.format(Locale.ROOT, "tp @p %.1f %d %.1f %.1f 5", stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5, to.toYRot()));
        this.sp.getServer().runCommand("gamemode survival @p");
        this.ctx.waitTicks(60);
        // стена над дверью и рядом с ней
        List<BlockPos> wall = this.on(p -> {
            List<BlockPos> l = new java.util.ArrayList<>();
            for (int y = 0; y < 4; y++) {
                for (int k = -3; k <= 3; k++) {
                    BlockPos q = door[0].relative(to.getClockWise(), k).above(y);
                    if (k != 0 && p.level().getBlockState(q).isCollisionShapeFullBlock(p.level(), q)) {
                        l.add(q);
                    }
                }
            }

            return l;
        });
        this.check("есть что ломать: " + wall.size(), wall.size() >= 6);
        this.smash(wall.get(0));
        this.snap("alarm");
        String one = this.on(p -> LawService.debugCase(p, id));
        this.check("первый блок — предупреждение: " + one, one.contains("розыск «»") && !one.contains("дело"));
        this.smash(wall.get(1));
        this.ctx.waitTicks(10);
        String two = this.on(p -> LawService.debugCase(p, id));
        this.check("второй блок — дело: " + two, two.contains("дело"));
        this.smash(wall.get(2));
        this.until("розыск за дом банка", 200, () -> this.on(LawService::wanted));
        this.smash(wall.get(3));
        LOG.info("DKM-LAW банк: " + this.<String>on(p -> LawService.debugCase(p, id)));
        this.check("статья и ущерб записаны", this.on(p -> this.rec(p).wanted.equals(Crime.BANK) && this.rec(p).damage > 0 && this.rec(p).evidence >= 2));
        this.until("наряд выехал", 500, () -> this.on(p -> !Custody.debug(p).contains("патруль нет")));
        this.until("задержан", 2600, () -> this.on(LawService::jailed));
        this.snap("caught");
        // дальше — как у всех; проверяем только ремонт дома
        this.until("в изоляторе", 4000, () -> this.stage() == LawData.Record.HELD && !this.on(Custody::debugBusy));
        this.on(p -> {
            LawService.debugFree(p);
            return 0;
        });
        this.sp.getServer().runCommand("gamemode spectator @p");
        this.sp.getServer().runCommand(String.format(Locale.ROOT, "tp @p %.1f %d %.1f %.1f 10", stand.getX() + 0.5, stand.getY() + 3, stand.getZ() + 0.5, to.toYRot()));
        this.until("банк починил стену", 3400, () -> this.on(p -> BuildManager.damage(p.level(), BankData.get(p.level().getServer()).house(id))) == 0);
        this.snap("repaired");
        // взрыв
        this.sp.getServer().runCommand("gamemode survival @p");
        this.sp.getServer().runCommand(String.format(Locale.ROOT, "tp @p %.1f %d %.1f %.1f 5", stand.relative(to.getOpposite(), 9).getX() + 0.5, stand.getY() + 1, stand.relative(to.getOpposite(), 9).getZ() + 0.5, to.toYRot()));
        this.ctx.waitTicks(40);
        this.on(p -> {
            PrimedTnt t = new PrimedTnt(p.level(), out.getX() + 0.5, out.getY(), out.getZ() + 0.5, p);
            t.setFuse(30);
            return p.level().addFreshEntity(t) ? 1 : 0;
        });
        this.ctx.waitTicks(20);
        this.until("взрыв у дома банка — розыск", 700, () -> this.on(LawService::wanted));
        LOG.info("DKM-LAW банк: " + this.<String>on(p -> LawService.debugCase(p, id)));
        this.check("статья — взрыв", this.on(p -> this.rec(p).wanted.equals(Crime.BLAST)));
        this.snap("blast");
        LOG.info("DKM-LAW: ОШИБОК: {}", this.failures);
    }

    /** Набить карманы: всё это должны забрать, и половину — вернуть. */
    private void pack() {
        this.on(p -> {
            p.getInventory().clearContent();
            var inv = p.getInventory();
            inv.setItem(0, new ItemStack(ModItems.PHONE));
            inv.setItem(1, new ItemStack(net.minecraft.world.item.Items.EMERALD, 51));
            inv.setItem(3, new ItemStack(net.minecraft.world.item.Items.FLINT_AND_STEEL));
            inv.setItem(4, new ItemStack(net.minecraft.world.item.Items.TNT, 7));
            inv.setItem(5, new ItemStack(net.minecraft.world.item.Items.BREAD, 3));
            inv.setItem(12, new ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE));
            inv.setItem(20, new ItemStack(net.minecraft.world.item.Items.OAK_PLANKS, 40));
            inv.setItem(39, new ItemStack(net.minecraft.world.item.Items.IRON_HELMET));
            inv.setItem(40, new ItemStack(net.minecraft.world.item.Items.SHIELD));
            BankService.give(p, new ItemStack(Wallet.note(0), 2));
            return 0;
        });
    }

    private void watch(String what) {
        List<String> bad = this.on(p -> com.mavmavcat.domkredit.law.Watch.bad());
        for (String b : bad) {
            LOG.info("DKM-LAW место: {}", b);
        }

        this.check(what + ": никто не ходит по крышам и сквозь стены, тактов " + com.mavmavcat.domkredit.law.Watch.ticks() + ", не нашли дороги " + com.mavmavcat.domkredit.law.Watch.lost(), bad.isEmpty());
    }

    private void smash(BlockPos at) {
        this.on(p -> p.gameMode.destroyBlock(at) ? 1 : 0);
        this.ctx.waitTicks(12);
    }

    private String patrol() {
        return this.on(p -> {
            String s = Custody.debug(p);
            return s.substring(s.indexOf("патруль"));
        });
    }

    /** Тревога: наряд бросает всё и бежит в укрытие, до отбоя никого; участок разбит — только ищут, пока не отстроят. */
    private void halt() {
        this.street();
        this.on(p -> {
            com.mavmavcat.domkredit.law.Watch.start();
            LawService.debugWanted(p, Crime.BREAKING, 3, 12);
            return 0;
        });
        if (!this.until("наряд вышел из машины", 2400, () -> this.patrol().contains("вышли"))) {
            return;
        }

        this.on(p -> {
            Life.debugWar(true, -1);
            return 0;
        });
        for (int i = 0; i < 6; i++) {
            this.ctx.waitTicks(14);
            this.snap("run" + i);
            LOG.info("DKM-LAW сирена: {}", this.patrol());
        }

        this.until("наряд уехал в укрытие", 400, () -> this.patrol().contains("нет"));
        this.check("не задержан", !this.on(LawService::jailed));
        this.ctx.waitTicks(130);
        this.check("полицейских рядом нет: " + this.cops(), this.cops() == 0);
        boolean came = false;
        for (int i = 0; i < 40; i++) {
            this.ctx.waitTicks(40);
            came |= !this.patrol().contains("нет");
        }

        this.check("всю тревогу никто не приезжал", !came && !this.on(LawService::jailed) && this.on(p -> !this.rec(p).wanted.isEmpty()));
        this.on(p -> {
            Life.debugWar(false, -1);
            return 0;
        });
        this.until("после отбоя выехали снова", 1400, () -> !this.patrol().contains("нет"));
        // сирена, пока ещё едут: разворачиваются
        this.on(p -> {
            Life.debugWar(true, -1);
            return 0;
        });
        this.until("развернулись на полпути", 60, () -> this.patrol().contains("нет"));

        // прилёт по участку
        this.on(p -> {
            int[] b = PoliceHouse.box(p.level().getServer());
            int x = (b[0] + b[2]) / 2;
            int z = (b[1] + b[3]) / 2;
            com.mavmavcat.domkredit.war.WarService.debugScar(p.level(), com.mavmavcat.domkredit.war.Scar.POLICE, x, PoliceHouse.debugFloor(p.level().getServer()) + 4, z, "участок");
            return 0;
        });
        this.until("участок разбит", 200, () -> this.on(p -> PoliceHouse.broken(p.level().getServer())));
        this.on(p -> {
            Life.debugWar(false, -1);
            com.mavmavcat.domkredit.war.WarService.debugSky();
            return 0;
        });
        came = false;
        for (int i = 0; i < 90; i++) {
            this.ctx.waitTicks(40);
            came |= !this.patrol().contains("нет");
        }

        this.check("участок в обломках: никто не едет, но ищут", !came && this.on(p -> !this.rec(p).wanted.isEmpty() && PoliceHouse.broken(p.level().getServer())));
        // восемь часов ремонта
        for (int i = 0; i < 14 && this.on(p -> PoliceHouse.broken(p.level().getServer())); i++) {
            this.sp.getServer().runCommand("time add 1000");
            this.ctx.waitTicks(60);
        }

        this.check("участок отстроили", !this.on(p -> PoliceHouse.broken(p.level().getServer())));
        this.until("после ремонта приехали", 1800, () -> !this.patrol().contains("нет"));

        // взяли, повезли — а по участку прилетело, пока ехали
        if (this.until("задержан", 2400, () -> this.on(LawService::jailed))) {
            this.on(p -> {
                int[] b = PoliceHouse.box(p.level().getServer());
                com.mavmavcat.domkredit.war.WarService.debugScar(p.level(), com.mavmavcat.domkredit.war.Scar.POLICE, (b[0] + b[2]) / 2, PoliceHouse.debugFloor(p.level().getServer()) + 4, (b[1] + b[3]) / 2, "участок");
                return 0;
            });
            this.until("отпустили под подписку", 4000, () -> !this.on(LawService::jailed) && !this.on(Custody::debugBusy));
            this.check("вещи вернули, розыск остался", this.on(p -> !this.rec(p).wanted.isEmpty() && this.rec(p).stage == LawData.Record.FREE && com.mavmavcat.domkredit.law.Search.count(p) == 0));
        }

        this.watch("тревога");
    }

    private int cops() {
        return this.on(p -> p.level().getEntitiesOfClass(com.mavmavcat.domkredit.entity.PoliceEntity.class, p.getBoundingBox().inflate(60.0)).size());
    }

    /** Заседание: вопрос судьи, на колени, мольба, последнее слово, приговор. */
    private void trial() {
        LOG.info("DKM-LAW {}", this.sp.getServer().computeOnServer(Campus::debug));
        this.until("судья спрашивает", 6000, this::menu);
        this.ctx.waitTicks(6);
        this.snap("judge1");
        this.check("вину не признаёт", this.press("Нет, не признаю"));
        int[] down = {0};
        this.ctx.getInput().holdKey(o -> o.keyShift);
        boolean knees = this.until("встаёт на колени", 700, () -> this.menu() && this.on(p -> com.mavmavcat.domkredit.law.Probe.mode(p) == com.mavmavcat.domkredit.entity.EscortEntity.KNEEL));
        this.ctx.getInput().releaseKey(o -> o.keyShift);
        this.snap("knees");
        double[] away = {0.0};
        this.ctx.runOnClient(mc -> away[0] = mc.gameRenderer.getMainCamera().position().distanceTo(mc.player.position().add(0.0, 0.8, 0.0)));
        this.check("камера видит стоящего на коленях, а не сидит в голове: " + away[0], !knees || away[0] > 2.0);
        this.check("просит пощады", !knees || this.press("Пощадите"));
        for (int i = 0; knees && i < 5; i++) {
            this.ctx.waitTicks(30);
            this.snap("plea");
        }

        this.ctx.waitTicks(40);
        LOG.info("DKM-LAW мольба: {}", this.<Integer>on(p -> this.rec(p).mercy));
        this.until("последнее слово", 1600, this::menu);
        this.snap("judge2");
        this.check("последнее слово", this.press("невиновен"));
        this.until("приговор исполнен", 3000, () -> this.stage() != LawData.Record.TRIAL && !this.on(Custody::debugBusy));
        this.info("после суда");
        LOG.info("DKM-LAW история: " + this.<String>on(p -> String.join(" / ", this.rec(p).history)));
    }

    private void crime(boolean ready, String mode) {
        this.street();
        this.on(p -> {
            Wallet.earn(p, 600, "проверка");
            com.mavmavcat.domkredit.law.Watch.start();
            LawData.Record r = this.rec(p);
            r.convictions = 4;
            LawService.debugWanted(p, Crime.BREAKING, 3, 12);
            return 0;
        });
        this.pack();
        int card = this.on(p -> Wallet.have(p));
        if (!this.until("наряд выехал", 400, () -> this.on(p -> Custody.debug(p).contains("патруль нет") ? 0 : 1) == 1)) {
            return;
        }

        this.rest(card);
    }

    private void street() {
        // у дороги, в сотне блоков от участка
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
        this.sp.getServer().runCommand("tp @p " + at.getX() + " " + (at.getY() + 12) + " " + at.getZ());
        this.ctx.waitTicks(200);
        this.sp.getServer().runCommand("gamemode survival @p");
        this.sp.getServer().runCommand("effect give @p minecraft:slow_falling 12 0 true");
        this.ctx.waitTicks(160);
        this.sp.getServer().runCommand("time set 3000");
    }

    private void rest(int card) {
        if (!this.until("задержан", 2200, () -> this.on(LawService::jailed))) {
            return;
        }

        this.until("в изоляторе", 3600, () -> this.stage() == LawData.Record.HELD && !this.on(Custody::debugBusy));
        Plot h = this.on(p -> PoliceHouse.plot(LawData.get(p.level().getServer())));
        BlockPos cell = this.on(p -> p.blockPosition());
        this.check("камера в здании участка: " + cell.toShortString(), Math.sqrt(cell.distSqr(h.at(3, 1, 6))) < 9.0);
        String got = this.on(com.mavmavcat.domkredit.law.Search::debug);
        LOG.info("DKM-LAW обыск: {}", got);
        this.check("изъяли всё, карманы пустые", got.contains("при себе 0") && got.contains("phone×1") && got.contains("emerald×51") && got.contains("iron_helmet") && got.contains("shield") && got.contains("oak_planks×40"));
        this.check("взрывчатку и огниво не вернут", !got.contains("tnt") && !got.contains("flint") && this.on(p -> this.rec(p).found) == 3);
        this.check("наличные на карте: было " + card + ", стало " + this.on(p -> Wallet.have(p)), this.on(p -> Wallet.have(p)) == card);
        this.check("платить есть чем: изумруды со склада", this.on(p -> Wallet.able(p)) > this.on(p -> Wallet.have(p)));
        this.until("следователь спрашивает", 2400, this::menu);
        this.ctx.waitTicks(6);
        this.snap("ask1");
        this.check("ответ 1: не признаёт", this.press("Это не я"));
        this.ctx.waitTicks(10);
        this.snap("ask2");
        this.check("ответ 2: раскаяние", this.press("Не подумал"));
        this.ctx.waitTicks(10);
        this.snap("ask3");
        if (this.press("«В ")) {
            // отпирался при записи — следователь проверяет память
            this.ctx.waitTicks(10);
            this.snap("ask4");
        }

        this.check("ответ 3: платить не будет", this.press("Не буду"));
        this.until("увезли в суд", 4000, () -> this.stage() == LawData.Record.TRIAL);
        this.trial();
        if (this.stage() == LawData.Record.COLONY) {
            this.colony();
        } else {
            this.check("ожидалась колония, стадия " + this.stage(), false);
        }
    }

    private void colony() {
        this.ctx.waitTicks(60);
        this.snap("arrived");
        long before = this.on(p -> this.rec(p).termLeft);
        this.time(4000);
        this.info("работа");
        for (int i = 0; i < 4; i++) {
            this.go(94.0, 22.0, -90, 10);
            this.use(95, 1, 21);
            this.go(89.5, 21.7, 180, 20);
            for (int k = 0; k < 4; k++) {
                this.use(89, 1, 20);
            }

            if (i == 0) {
                this.snap("sewing");
            }

            this.go(94.0, 27.5, -90, 10);
            this.use(95, 1, 27);
        }

        this.info("после смены");
        this.check("норма сшита, счёт 16, поощрение", this.on(p -> this.rec(p).sewn == 4 && this.rec(p).account == 16 && this.rec(p).goods == 1));
        this.time(6200);
        this.go(69.5, 41.3, 0, 5);
        this.ctx.waitTicks(200);
        this.snap("lunch");
        this.talk(OfficerEntity.COOK, null);
        this.snap("cook");
        this.check("обед выдан", this.press("Получить порцию"));
        this.ctx.runOnClient(mc -> mc.setScreen(null));
        this.time(10200);
        this.go(70.5, 26.5, 180, 0);
        this.until("вызвали на проверке", 900, this::menu);
        this.snap("roll");
        this.info("проверка");
        this.press("«Я!»");
        this.until("на проверке отметили", 600, () -> this.on(p -> (this.rec(p).marks & 2) != 0));
        this.until("проверка окончена", 900, () -> this.on(com.mavmavcat.domkredit.law.Life::debugIdle));
        this.time(12500);
        this.go(61.6, 20.5, 90, 10);
        this.use(60, 2, 20);
        this.go(51.5, 54.0, 0, 20);
        this.use(51, 1, 55);
        this.snap("library_in");
        this.go(72.5, 53.0, 0, 10);
        this.use(72, 2, 54);
        this.snap("gym");
        this.info("личное время");
        this.go(48.5, 19.6, 180, 0);
        this.talk(OfficerEntity.WARDEN, null);
        this.snap("warden");
        this.ctx.runOnClient(mc -> mc.setScreen(null));
        this.go(77.5, 41.6, 0, 0);
        this.talk(OfficerEntity.KEEPER, null);
        this.snap("shop");
        this.check("пополнил счёт", this.press("Положить на счёт"));
        this.ctx.runOnClient(mc -> mc.setScreen(null));
        this.go(52.0, 37.0, -45, 5);
        this.ctx.waitTicks(100);
        this.talk(OfficerEntity.INMATE, "Михалыч");
        this.snap("spoon");
        this.check("ложка куплена", this.press("Купить ложку") && this.on(p -> this.rec(p).spoon));
        this.ctx.runOnClient(mc -> mc.setScreen(null));
        // ночь: сон до утра
        this.on(p -> {
            this.rec(p).termLeft += 12000L;
            return 0;
        });
        this.time(16300);
        this.go(44.8, 36.5, 90, 20);
        this.ctx.waitTicks(260);
        this.snap("night");
        this.info("ночь");
        long day = this.on(p -> p.level().getDayTime());
        this.use(43, 1, 36);
        this.check("окно койки: лечь спать", this.press("Спать до утра"));
        this.ctx.waitTicks(120);
        this.check("проспал до утра: " + day + " → " + this.on(p -> p.level().getDayTime()), this.on(p -> Math.floorMod(p.level().getDayTime(), 24000L)) < 400L);
        this.info("утро");
        this.check("срок уменьшается: " + before + " → " + this.on(p -> this.rec(p).termLeft), this.on(p -> this.rec(p).termLeft) < before - 3000L);
        this.dig();
    }

    /** Подкоп, побег, попутка до дома и новое задержание. */
    private void dig() {
        // срок в проверке прокручен, добавим, чтобы не вышел на свободу раньше
        this.on(p -> {
            this.rec(p).termLeft += 48000L;
            return 0;
        });
        this.time(16300);
        this.go(43.5, 37.5, 90, 30);
        for (int i = 0; i < 70 && this.on(p -> this.rec(p).stage) == LawData.Record.COLONY && !this.on(p -> Custody.debugStep(p).contains("побег")); i++) {
            this.use(41, 2, 37);
            if (i == 6) {
                this.snap("dig");
            }

            if (this.on(p -> this.rec(p).shizo > 0L || Life.debug(p).contains("ШИЗО"))) {
                this.info("попался на подкопе");
                this.snap("shizo");
                // сначала пусть доведут до карцера: иначе сцена вернёт срок, который мы тут сбросим
                this.ctx.waitTicks(20);
                this.until("довели до карцера", 1600, () -> this.on(Life::debugIdle));
                this.on(p -> {
                    this.rec(p).shizo = 0L;
                    this.rec(p).spoon = true;
                    this.rec(p).bads = 0;
                    return 0;
                });
                this.ctx.waitTicks(30);
                this.go(43.5, 37.5, 90, 30);
                this.time(16400);
            }
        }

        this.until("сбежал", 400, () -> !this.on(LawService::jailed) && !this.on(p -> Custody.debugStep(p).contains("побег")));
        this.ctx.waitTicks(20);
        this.snap("outside");
        this.check("в розыске за побег", this.on(LawService::wanted));
        this.go(40.0, 5.5, 90, 0);
        this.ctx.getInput().holdKey(o -> o.keyShift);
        this.until("попутка довезла", 600, () -> this.on(p -> !Custody.debugBusy(p) && p.getInventory().countItem(ModItems.PHONE) > 0));
        this.ctx.getInput().releaseKey(o -> o.keyShift);
        this.ctx.waitTicks(100);
        this.snap("home");
        LOG.info("DKM-LAW история: " + this.<String>on(p -> String.join(" / ", this.rec(p).history)));
        // и снова поймали: теперь убегает
        this.until("снова задержан", 4000, () -> this.on(LawService::jailed));
        if (this.stage() == LawData.Record.COLONY) {
            // погоня нашла раньше, чем наряд у дома: тогда сразу карцер
            this.until("снова в карцере", 3600, () -> this.on(p -> this.rec(p).shizo > 0L && Life.debugIdle(p)));
        } else {
            this.until("снова в изоляторе", 3600, () -> this.stage() == LawData.Record.HELD && !this.on(Custody::debugBusy));
        }

        this.info("конец");
    }
}

package com.mavmavcat.domkredit.test;

import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.bank.Wallet;
import com.mavmavcat.domkredit.client.MenuScreen;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import com.mavmavcat.domkredit.entity.SuspectEntity;
import com.mavmavcat.domkredit.grid.Plot;
import com.mavmavcat.domkredit.law.LawData;
import com.mavmavcat.domkredit.law.LawService;
import com.mavmavcat.domkredit.law.PoliceHouse;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Участок полиции: штраф у стойки, явка с повинной, дружина, розыск, бюро находок (включается -Ddkm.policeTest). */
public class PoliceClientGameTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("DKM-POLICE");
    private int failures;
    private TestSingleplayerContext sp;
    private ClientGameTestContext ctx;

    private void check(String what, boolean ok) {
        if (ok) {
            LOG.info("DKM-POLICE OK: {}", what);
        } else {
            this.failures++;
            LOG.error("DKM-POLICE FAIL: {}", what);
        }
    }

    private <T> T on(Function<ServerPlayer, T> f) {
        return this.sp.getServer().computeOnServer((MinecraftServer s) -> f.apply(s.getPlayerList().getPlayers().get(0)));
    }

    private static OfficerEntity officer(ServerPlayer p, int role) {
        List<OfficerEntity> l = p.level().getEntitiesOfClass(OfficerEntity.class, p.getBoundingBox().inflate(40.0), o -> o.role() == role);
        return l.isEmpty() ? null : l.get(0);
    }

    /** Нажать кнопку меню, на которой есть этот текст. */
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
        this.ctx.waitTicks(20);
        return ok;
    }

    private void eye(double[] e, String name, int wait) {
        double dx = e[3] - e[0];
        double dy = e[4] - e[1] - 1.6;
        double dz = e[5] - e[2];
        this.sp.getServer().runCommand(String.format(Locale.ROOT, "tp @p %.1f %.1f %.1f %.1f %.1f", e[0], e[1], e[2], Math.toDegrees(Math.atan2(-dx, dz)), Math.toDegrees(-Math.atan2(dy, Math.hypot(dx, dz)))));
        this.ctx.waitTicks(wait);
        this.ctx.takeScreenshot(name);
    }

    private double[] view(Plot p, double u, double y, double t, double lu, double ly, double lt) {
        BlockPos a = p.at((int)u, 0, (int)t);
        BlockPos b = p.at((int)lu, 0, (int)lt);
        return new double[]{a.getX() + 0.5, p.y() + y, a.getZ() + 0.5, b.getX() + 0.5, p.y() + ly, b.getZ() + 0.5};
    }

    private void talk(int role) {
        this.sp.getServer().runOnServer(s -> {
            ServerPlayer p = s.getPlayerList().getPlayers().get(0);
            OfficerEntity o = officer(p, role);
            if (o != null) {
                o.interact(p, InteractionHand.MAIN_HAND);
            }
        });
        this.ctx.waitTicks(20);
    }

    @Override
    public void runTest(ClientGameTestContext ctx) {
        if (System.getProperty("dkm.policeTest") == null) {
            return;
        }

        this.ctx = ctx;
        String seed = System.getProperty("dkm.seed", "777");
        ctx.runOnClient(mc -> {
            mc.options.renderDistance().set(8);
            mc.options.simulationDistance().set(5);
        });
        try (TestSingleplayerContext world = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(seed)).create()) {
            this.sp = world;
            ctx.waitTicks(100);
            world.getServer().runCommand("gamemode spectator @p");
            world.getServer().runCommand("time set noon");
            world.getServer().runCommand("gamerule advance_time false");
            boolean ready = false;
            for (int i = 0; i < 140 && !ready; i++) {
                ctx.waitTicks(60);
                ready = world.getServer().computeOnServer(PoliceHouse::ready);
            }

            this.check("участок построен: " + world.getServer().computeOnServer(PoliceHouse::debugBuild), ready);
            if (!ready) {
                return;
            }

            Plot p = world.getServer().computeOnServer(s -> PoliceHouse.plot(LawData.get(s)));
            this.eye(this.view(p, 0, 11, -14, 9, 4, 6), "police_front", 300);
            this.eye(this.view(p, 22, 15, -6, 8, 6, 7), "police_side", 60);
            this.eye(this.view(p, 9, 1.4, 3, 7, 2, 8), "police_lobby", 60);
            this.eye(this.view(p, 5, 1.4, 4, 2, 1.5, 4), "police_cell", 40);
            this.eye(this.view(p, 7, 6.4, 3, 3, 6.8, 7), "police_chief", 40);
            this.eye(this.view(p, 9, 6.4, 7, 13, 7, 4), "police_ops", 40);
            this.eye(this.view(p, 13, 1.4, 11, 8, 2.5, 11), "police_stairs", 40);
            world.getServer().runCommand("gamemode survival @p");
            this.eye(this.view(p, 8, 1, 4, 8, 1.2, 8), "police_duty", 60);
            this.check("дежурный на месте", this.on(q -> officer(q, OfficerEntity.DUTY) != null));
            this.check("начальник на месте", this.on(q -> officer(q, OfficerEntity.CHIEF) != null));
            this.check("бюро находок работает", this.on(q -> officer(q, OfficerEntity.CLERK) != null));

            // штраф со скидкой
            this.on(q -> {
                Wallet.earn(q, 1000, "проверка");
                BankData.get(q.level().getServer()).addFine(q.getUUID(), 80, "ticket", "проверка", null, -1, 0L);
                return 0;
            });
            int had = this.on(Wallet::have);
            this.talk(OfficerEntity.DUTY);
            ctx.takeScreenshot("police_menu_duty");
            this.check("кнопка «Оплатить штраф» нажата", this.press("Оплатить штраф"));
            int spent = had - this.on(Wallet::have);
            this.check("штраф 80 оплачен за 60 (списано " + spent + ")", spent == 60 && this.on(q -> BankData.get(q.level().getServer()).fines(q.getUUID())) == 0);
            this.check("справка выдана", this.press("Справка") && this.on(PoliceHouse::certified) && this.on(q -> q.getInventory().countItem(Items.PAPER)) == 1);
            ctx.runOnClient(mc -> mc.setScreen(null));

            // явка с повинной: серьёзное дело — скрутка у стойки, изолятор, явка записана как признание; мелочь — сразу полсрока
            for (boolean petty : new boolean[]{false, true}) {
                String name = petty ? "мелочь" : "серьёзное";
                this.on(q -> {
                    LawData.Record r = LawData.get(q.level().getServer()).record(q.getUUID());
                    r.wanted = petty ? "незаконное проникновение в чужой дом" : "порча чужого дома";
                    r.sentence = 90;
                    r.nextPatrol = q.level().getServer().overworld().getGameTime() + 99999L;
                    return 0;
                });
                this.talk(OfficerEntity.DUTY);
                ctx.takeScreenshot("police_menu_wanted_" + (petty ? 1 : 0));
                this.check(name + ": кнопка «Явка с повинной» нажата", this.press("Явка с повинной"));
                ctx.runOnClient(mc -> mc.setScreen(null));
                int shots = 0;
                boolean down = false;
                for (int i = 0; i < 90 && this.on(com.mavmavcat.domkredit.law.Custody::debugBusy); i++) {
                    ctx.waitTicks(10);
                    int mode = this.on(q -> q.getVehicle() instanceof com.mavmavcat.domkredit.entity.EscortEntity e ? e.mode() : -1);
                    down |= mode == com.mavmavcat.domkredit.entity.EscortEntity.DOWN;
                    if (i % 6 == 2 && shots < 9) {
                        ctx.takeScreenshot("police_come_" + (petty ? 1 : 0) + "_" + shots++);
                    }
                }

                this.check(name + ": положили и надели наручники", down);
                if (petty) {
                    this.check("посадили в камеру участка на 45 с", this.on(q -> LawService.jailed(q) && LawData.get(q.level().getServer()).record(q.getUUID()).sentence == 45));
                } else {
                    this.check("серьёзное: ждёт следователя, признание записано", this.on(q -> {
                        LawData.Record r = LawData.get(q.level().getServer()).record(q.getUUID());
                        return r.jailed && r.stage == LawData.Record.HELD && r.confessed && r.sorry;
                    }));
                }

                ctx.waitTicks(20);
                BlockPos cell = this.on(Entity::blockPosition);
                double off = Math.sqrt(cell.distSqr(p.at(3, 1, 6)));
                this.check(name + ": камера — в здании участка (" + cell.toShortString() + ")", off < 9.0);
                ctx.takeScreenshot("police_jail_" + (petty ? 1 : 0));
                this.on(q -> {
                    LawData.Record r = LawData.get(q.level().getServer()).record(q.getUUID());
                    r.stage = LawData.Record.JAIL;
                    r.jailLeft = 2;
                    return 0;
                });
                ctx.waitTicks(80);
                this.check(name + ": отпустили", !this.on(LawService::jailed));
            }

            // дружина: обход
            this.eye(this.view(p, 4, 6, 3, 4, 6.6, 6), "police_chief_talk", 40);
            this.talk(OfficerEntity.CHIEF);
            this.check("вступил в дружину", this.press("Вступить в дружину"));
            ctx.takeScreenshot("police_menu_chief");
            this.check("обход взят", this.press("Обход города"));
            ctx.runOnClient(mc -> mc.setScreen(null));
            had = this.on(Wallet::have);
            for (int i = 0; i < 4; i++) {
                long at = this.on(q -> {
                    LawData.Record r = LawData.get(q.level().getServer()).record(q.getUUID());
                    return r.task == 1 ? r.points[r.step] : 0L;
                });
                if (at == 0L) {
                    break;
                }

                BlockPos b = BlockPos.of(at);
                world.getServer().runCommand("tp @p " + (b.getX() + 14) + " " + (b.getY() + 6) + " " + b.getZ() + " 90 20");
                world.getServer().runCommand("gamemode spectator @p");
                ctx.waitTicks(40);
                if (i == 0) {
                    ctx.takeScreenshot("police_patrol");
                }

                world.getServer().runCommand("tp @p " + b.getX() + " " + (b.getY() + 1) + " " + b.getZ());
                ctx.waitTicks(30);
            }

            int won = this.on(Wallet::have) - had;
            this.check("обход оплачен (+" + won + ")", won == 90 && this.on(q -> LawData.get(q.level().getServer()).record(q.getUUID()).patrols) == 1);

            // розыск
            this.on(q -> LawData.get(q.level().getServer()).record(q.getUUID()).restUntil = 0L);
            world.getServer().runCommand("gamemode creative @p");
            this.eye(this.view(p, 4, 6, 3, 4, 6.6, 6), "police_chief_hunt", 40);
            this.talk(OfficerEntity.CHIEF);
            this.check("розыск взят", this.press("Розыск"));
            ctx.runOnClient(mc -> mc.setScreen(null));
            BlockPos lair = BlockPos.of(this.on(q -> {
                LawData.Record r = LawData.get(q.level().getServer()).record(q.getUUID());
                return r.task == 2 ? r.points[0] : 0L;
            }));
            world.getServer().runCommand("tp @p " + (lair.getX() + 16) + " " + (lair.getY() + 8) + " " + lair.getZ() + " 90 20");
            ctx.waitTicks(100);
            had = this.on(Wallet::have);
            boolean met = this.on(q -> !this.suspects(q).isEmpty());
            this.check("подозреваемый появился", met);
            for (int i = 0; i < 12 && met && this.on(PoliceHouse::hunts); i++) {
                this.on(q -> {
                    List<SuspectEntity> l = this.suspects(q);
                    if (!l.isEmpty()) {
                        l.get(0).interact(q, InteractionHand.MAIN_HAND);
                    }

                    return 0;
                });
                if (i == 1) {
                    ctx.takeScreenshot("police_hunt");
                }

                ctx.waitTicks(16);
            }

            won = this.on(Wallet::have) - had;
            this.check("пойман, награда (+" + won + ")", won == 150 && this.on(q -> LawData.get(q.level().getServer()).record(q.getUUID()).catches) == 1);

            // бюро находок: вещь, пролежавшая пять минут, находится в участке
            this.eye(this.view(p, 13, 1, 4, 13, 1.6, 6), "police_lost", 60);
            this.on(q -> {
                ItemEntity e = new ItemEntity(q.level(), q.getX(), q.getY(), q.getZ(), new ItemStack(Items.DIAMOND, 3));
                e.addTag("dkm_lost:" + q.getUUID());
                e.setNeverPickUp();
                q.level().addFreshEntity(e);
                for (int i = 0; i < 6001 && e.isAlive(); i++) {
                    e.tick();
                }

                return 0;
            });
            ctx.waitTicks(10);
            this.talk(OfficerEntity.CLERK);
            ctx.takeScreenshot("police_menu_lost");
            this.check("находка вернулась", this.press("Забрать находки") && this.on(q -> q.getInventory().countItem(Items.DIAMOND)) == 3);
            ctx.runOnClient(mc -> mc.setScreen(null));
        }

        LOG.info("DKM-POLICE: ОШИБОК: {}", this.failures);
    }

    private List<SuspectEntity> suspects(ServerPlayer q) {
        return q.level().getEntitiesOfClass(SuspectEntity.class, new AABB(q.blockPosition()).inflate(90.0));
    }
}

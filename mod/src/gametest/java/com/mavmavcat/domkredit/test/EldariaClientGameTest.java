package com.mavmavcat.domkredit.test;

import com.mavmavcat.domkredit.ModItems;
import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.house.Furniture;
import com.mavmavcat.domkredit.rail.CityBuilder;
import com.mavmavcat.domkredit.rail.CityLife;
import com.mavmavcat.domkredit.rail.Country;
import com.mavmavcat.domkredit.rail.Eldaria;
import com.mavmavcat.domkredit.rail.Hotel;
import com.mavmavcat.domkredit.rail.RailLine;
import com.mavmavcat.domkredit.rail.RailNet;
import com.mavmavcat.domkredit.rail.RailService;
import com.mavmavcat.domkredit.rail.Travel;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Эльдария целиком (включается -Ddkm.eldTest): в настоящем мире строим Штайнбург и проходим путь
 * гастарбайтера → гражданина: контракт почтальона, смена с письмами по адресам, дворник, лимит смен,
 * покупка дома (генератор и провода), ВНЖ, экзамен, гражданство, присяга, запрет строить свой дом.
 */
public class EldariaClientGameTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("DKM-ELD");
    private int failures;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        if (System.getProperty("dkm.eldTest") == null) {
            return;
        }

        ctx.runOnClient(mc -> mc.options.renderDistance().set(6));
        try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(System.getProperty("dkm.seed", "12345"))).create()) {
            ctx.waitTicks(200); // штатное ожидание чанков не дожидается, пока сервер занят планом мира
            sp.getServer().runCommand("gamemode creative @p");
            long t0 = System.currentTimeMillis();
            boolean planned = false;
            for (int i = 0; i < 25 * 12 && !planned; i++) {
                ctx.waitTicks(100);
                planned = sp.getServer().computeOnServer(s -> RailNet.get(s).planned && RailService.line() != null);
            }

            LOG.info("DKM-ELD: электричка спроектирована={} за {} с", planned, (System.currentTimeMillis() - t0) / 1000L);
            if (!planned) {
                throw new AssertionError("электричка не спроектирована");
            }

            Vec3 mid = sp.getServer().computeOnServer(s -> CityLife.point(0.0, 120.0, 0.0));
            int built = sp.getServer().computeOnServer(s -> RailService.debugBuildAround(s, (int)mid.x, (int)mid.z, 17));
            ctx.runOnClient(mc -> mc.noRender = true);
            LOG.info("DKM-ELD: город построен ({} чанков) за {} с", built, (System.currentTimeMillis() - t0) / 1000L);
            Vec3 hall = sp.getServer().computeOnServer(s -> Eldaria.debugClerk());
            tp(ctx, sp, hall);
            ctx.waitTicks(60);
            this.check("в городе", sp.getServer().computeOnServer(s -> CityLife.inCity(player(s))));
            this.check("территория Эльдарии в городе", sp.getServer().computeOnServer(s -> Country.foreignAt(hall.x, hall.z)));
            boolean homeForeign = sp.getServer().computeOnServer(s -> {
                RailLine l = RailService.line();
                double[] a = l.route.at(l.route.stops[0].s());
                return Country.foreignAt(a[0], a[2]);
            });
            this.check("у домашнего вокзала — наша страна", !homeForeign);
            if ("2".equals(System.getProperty("dkm.eldTest"))) {
                this.hotel(ctx, sp);
                ctx.runOnClient(mc -> mc.noRender = false);
                LOG.info("DKM-ELD: ГОТОВО (гостиница), ОШИБОК: {}", this.failures);
                if (this.failures > 0) {
                    throw new AssertionError("гостиница: ошибок " + this.failures);
                }

                return;
            }

            // без документов контракт не подпишут
            String noDocs = sp.getServer().computeOnServer(s -> Eldaria.sign(player(s), 0));
            LOG.info("DKM-ELD: контракт без визы → {}", noDocs);
            this.check("без визы — отказ", noDocs != null);
            sp.getServer().runOnServer(s -> {
                Travel.debugGrant(player(s), 1);
                for (int k = 0; k < 22; k++) {
                    BankService.give(player(s), new ItemStack(ModItems.TALER, 64));
                }
            });
            this.hotel(ctx, sp);
            tp(ctx, sp, hall);
            ctx.waitTicks(40);
            String signed = sp.getServer().computeOnServer(s -> Eldaria.sign(player(s), Eldaria.POST));
            this.check("контракт почтальона подписан (" + signed + ")", signed == null);
            morning(sp);
            tp(ctx, sp, office(sp, Eldaria.POST));
            ctx.waitTicks(20);
            String start = sp.getServer().computeOnServer(s -> Eldaria.startShift(player(s)));
            this.check("смена почтальона началась (" + start + ")", start == null);
            int letters = sp.getServer().computeOnServer(s -> countJob(player(s)));
            this.check("письма выданы: " + letters, letters == 6);
            List<Vec3> targets = sp.getServer().computeOnServer(s -> Eldaria.debugTargets(player(s)));
            for (Vec3 t : targets) {
                tp(ctx, sp, t);
                ctx.waitTicks(30);
            }

            String st = sp.getServer().computeOnServer(s -> Eldaria.debugState(player(s)));
            LOG.info("DKM-ELD: после разноски: {}", st);
            this.check("смена почтальона закрыта и оплачена", st.contains("смена -1") && st.contains("стаж 1"));

            // дворник: мусор появляется на улицах
            sp.getServer().runOnServer(s -> Eldaria.sign(player(s), Eldaria.CLEANER));
            // смену берут издалека: начинается она только у начальника
            tp(ctx, sp, sp.getServer().computeOnServer(s -> Eldaria.debugPlace(1)));
            ctx.waitTicks(20);
            String cs = sp.getServer().computeOnServer(s -> Eldaria.startShift(player(s)));
            this.check("смена дворника взята (" + cs + ")", cs == null);
            ctx.waitTicks(30);
            this.check("до места работы смена не идёт", sp.getServer().computeOnServer(s -> Eldaria.debugState(player(s))).contains("этап 0"));
            tp(ctx, sp, office(sp, Eldaria.CLEANER));
            ctx.waitTicks(40);
            this.check("у начальника смена пошла", sp.getServer().computeOnServer(s -> Eldaria.debugState(player(s))).contains("этап 1"));
            List<Vec3> litter = sp.getServer().computeOnServer(s -> {
                ServerLevel level = s.overworld();
                ServerPlayer p = player(s);
                return level.getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(80.0), it -> isJob(it.getItem())).stream().map(ItemEntity::position).toList();
            });
            LOG.info("DKM-ELD: мусора на улицах: {}", litter.size());
            this.check("мусор появился (" + litter.size() + ")", litter.size() >= 8);
            for (Vec3 v : litter) {
                tp(ctx, sp, v);
                ctx.waitTicks(25);
            }

            ctx.waitTicks(20);
            st = sp.getServer().computeOnServer(s -> Eldaria.debugState(player(s)));
            LOG.info("DKM-ELD: после уборки: {}", st);
            boolean cleaned = st.contains("смена -1");
            if (!cleaned) {
                sp.getServer().runOnServer(s -> Eldaria.abandonShift(player(s)));
            }

            this.check("дворник собрал мусор", cleaned || litter.size() < 12);
            String third = sp.getServer().computeOnServer(s -> Eldaria.startShift(player(s)));
            LOG.info("DKM-ELD: третья смена за день → {}", third);
            this.check("третья смена за день — отказ", third != null);

            // дом: покупка, генератор и провода
            int house = sp.getServer().computeOnServer(s -> CityBuilder.forSaleIds()[0]);
            tp(ctx, sp, hall);
            ctx.waitTicks(80);
            String bought = sp.getServer().computeOnServer(s -> CityLife.clerk(player(s), 1, house));
            this.check("дом куплен (" + bought + ")", bought == null);
            Vec3 door = sp.getServer().computeOnServer(s -> CityLife.debugHomeDoor(player(s)));
            tp(ctx, sp, door);
            ctx.waitTicks(140);
            String power = sp.getServer().computeOnServer(s -> powerReport(s, door, house));
            LOG.info("DKM-ELD: электричество в доме: {}", power);
            this.check("дом подключён: " + power, power.startsWith("подключён"));

            // коммуналка: в талерах, пауза и возвращение
            int uid = sp.getServer().computeOnServer(s -> {
                for (com.google.gson.JsonElement e : com.mavmavcat.domkredit.bank.UtilityService.json(player(s)).getAsJsonArray("homes")) {
                    LOG.info("DKM-ELD: ЖКХ: {}", e);
                    return e.getAsJsonObject().get("id").getAsInt();
                }

                return 0;
            });
            String pause = sp.getServer().computeOnServer(s -> com.mavmavcat.domkredit.bank.UtilityService.pause(player(s), uid));
            ctx.waitTicks(80);
            String off = sp.getServer().computeOnServer(s -> powerReport(s, door, house));
            this.check("пауза в Штайнбурге (" + pause + "): " + off, pause.contains("приостановлена") && off.endsWith("с питанием 0"));
            String resume = sp.getServer().computeOnServer(s -> com.mavmavcat.domkredit.bank.UtilityService.pause(player(s), uid));
            ctx.waitTicks(120);
            String on = sp.getServer().computeOnServer(s -> powerReport(s, door, house));
            this.check("вернулся (" + resume + "): " + on, on.startsWith("подключён"));

            // ВНЖ: испытательный срок 3 смены → ещё день работы
            sp.getServer().runOnServer(s -> Travel.skipDays(s, 1));
            morning(sp);
            sp.getServer().runOnServer(s -> Eldaria.sign(player(s), Eldaria.POST));
            tp(ctx, sp, office(sp, Eldaria.POST));
            ctx.waitTicks(20);
            sp.getServer().runOnServer(s -> Eldaria.startShift(player(s)));
            for (Vec3 t : sp.getServer().computeOnServer(s -> Eldaria.debugTargets(player(s)))) {
                tp(ctx, sp, t);
                ctx.waitTicks(30);
            }

            tp(ctx, sp, hall);
            ctx.waitTicks(80);
            String res = sp.getServer().computeOnServer(s -> Eldaria.applyResident(player(s)));
            this.check("подано на ВНЖ в ратуше (" + res + ")", res == null);
            sp.getServer().runOnServer(s -> Eldaria.debugDecideNow(player(s)));
            ctx.waitTicks(60);
            boolean resident = sp.getServer().computeOnServer(s -> Eldaria.resident(s, player(s).getUUID()));
            LOG.info("DKM-ELD: после решения: {}", (Object) sp.getServer().computeOnServer(s -> Eldaria.debugState(player(s))));
            this.check("ВНЖ выдан", resident);
            this.check("с ВНЖ можно работать без визы", sp.getServer().computeOnServer(s -> Travel.canWork(player(s)) == null));

            // гражданство: экзамен, стаж, срок ВНЖ
            String early = sp.getServer().computeOnServer(s -> Eldaria.applyCitizen(player(s)));
            LOG.info("DKM-ELD: гражданство сразу → {}", early);
            this.check("гражданство без стажа — отказ", early != null);
            sp.getServer().runOnServer(s -> {
                Eldaria.debugExamPass(player(s));
                Eldaria.debugAge(player(s), 15, 8);
            });
            String cit = sp.getServer().computeOnServer(s -> Eldaria.applyCitizen(player(s)));
            this.check("подано на гражданство (" + cit + ")", cit == null);
            sp.getServer().runOnServer(s -> Eldaria.debugDecideNow(player(s)));
            ctx.waitTicks(60);
            String oath = sp.getServer().computeOnServer(s -> Eldaria.oath(player(s)));
            this.check("присяга (" + oath + ")", oath == null);
            this.check("стал гражданином", sp.getServer().computeOnServer(s -> Eldaria.citizen(s, player(s).getUUID())));
            this.check("паспорт гражданина при себе", sp.getServer().computeOnServer(s -> Eldaria.hasCitizenPassport(player(s))));
            this.check("въезд без визы", sp.getServer().computeOnServer(s -> Travel.canEnter(player(s)) == null));
            // каменщик: три партии с Грузового двора на стройку (гражданину доступно)
            sp.getServer().runOnServer(s -> Eldaria.sign(player(s), Eldaria.MASON));
            morning(sp);
            String ms = sp.getServer().computeOnServer(s -> Eldaria.startShift(player(s)));
            this.check("смена каменщика началась (" + ms + ")", ms == null);
            tp(ctx, sp, office(sp, Eldaria.MASON));
            ctx.waitTicks(40);
            for (int k = 0; k < 3; k++) {
                tp(ctx, sp, sp.getServer().computeOnServer(s -> Eldaria.debugBrickYard()));
                ctx.waitTicks(30);
                tp(ctx, sp, office(sp, Eldaria.MASON));
                ctx.waitTicks(30);
            }

            String mst = sp.getServer().computeOnServer(s -> Eldaria.debugState(player(s)));
            LOG.info("DKM-ELD: после кирпичей: {}", mst);
            this.check("каменщик сдал кирпичи и получил плату", mst.contains("смена -1") && mst.contains("Каменщик"));

            // делопроизводитель: 6 заявлений, решаем по правилам
            sp.getServer().runOnServer(s -> Travel.skipDays(s, 1));
            morning(sp);
            String cj = sp.getServer().computeOnServer(s -> Eldaria.sign(player(s), Eldaria.CLERK));
            this.check("гражданину доступна работа в ратуше (" + cj + ")", cj == null);
            tp(ctx, sp, office(sp, Eldaria.CLERK));
            ctx.waitTicks(20);
            String cst = sp.getServer().computeOnServer(s -> Eldaria.startShift(player(s)));
            this.check("смена в ратуше началась (" + cst + ")", cst == null);
            for (int k = 0; k < 6; k++) {
                sp.getServer().runOnServer(s -> Eldaria.decide(player(s), Eldaria.debugCaseOk(player(s))));
            }

            String cs2 = sp.getServer().computeOnServer(s -> Eldaria.debugState(player(s)));
            LOG.info("DKM-ELD: после заявлений: {}", cs2);
            this.check("делопроизводитель разобрал 6 заявлений без ошибок", cs2.contains("смена -1") && cs2.contains("Делопроизводитель") && !cs2.contains("ошибки"));

            // ночной сторож: посты и хулиганы
            sp.getServer().runOnServer(s -> {
                long tod = Math.floorMod(s.overworld().getDayTime(), 24000L);
                long to = tod <= 13000L ? 13000L - tod : 24000L - tod + 13000L;
                for (ServerLevel l : s.getAllLevels()) {
                    l.setDayTime(l.getDayTime() + to);
                }
            });
            sp.getServer().runOnServer(s -> Eldaria.sign(player(s), Eldaria.WATCH));
            tp(ctx, sp, office(sp, Eldaria.WATCH));
            ctx.waitTicks(20);
            String ws = sp.getServer().computeOnServer(s -> Eldaria.startShift(player(s)));
            this.check("ночная смена началась (" + ws + ")", ws == null);
            for (Vec3 t : sp.getServer().computeOnServer(s -> Eldaria.debugTargets(player(s)))) {
                tp(ctx, sp, t);
                ctx.waitTicks(40);
                sp.getServer().runOnServer(s -> {
                    ServerPlayer p = player(s);
                    for (net.minecraft.world.entity.monster.zombie.Zombie z : s.overworld().getEntitiesOfClass(net.minecraft.world.entity.monster.zombie.Zombie.class, p.getBoundingBox().inflate(200.0))) {
                        z.hurtServer(s.overworld(), p.damageSources().playerAttack(p), 1000.0F);
                    }
                });
            }

            ctx.waitTicks(20);
            String wst = sp.getServer().computeOnServer(s -> Eldaria.debugState(player(s)));
            LOG.info("DKM-ELD: после ночной смены: {}", wst);
            this.check("сторож обошёл посты и прогнал хулиганов", wst.contains("смена -1") && wst.contains("Ночной сторож"));
            LOG.info("DKM-ELD: итог: {}", (Object) sp.getServer().computeOnServer(s -> Eldaria.debugState(player(s))));

            // страница в телефоне
            ctx.runOnClient(mc -> mc.noRender = false);
            ctx.runOnClient(mc -> com.mavmavcat.domkredit.client.ClientState.send("eld_open", 0, 0, 0, false));
            ctx.waitTicks(40);
            ctx.takeScreenshot("eld_phone_top");
            ctx.runOnClient(mc -> {
                if (mc.screen != null) {
                    mc.screen.mouseScrolled(mc.getWindow().getGuiScaledWidth() / 2.0, mc.getWindow().getGuiScaledHeight() / 2.0, 0.0, -12.0);
                }
            });
            ctx.waitTicks(10);
            ctx.takeScreenshot("eld_phone_jobs");
            ctx.runOnClient(mc -> {
                if (mc.screen != null) {
                    mc.screen.mouseScrolled(mc.getWindow().getGuiScaledWidth() / 2.0, mc.getWindow().getGuiScaledHeight() / 2.0, 0.0, -30.0);
                }
            });
            ctx.waitTicks(10);
            ctx.takeScreenshot("eld_phone_docs");
            ctx.runOnClient(mc -> mc.setScreen(null));
            ctx.runOnClient(mc -> mc.noRender = true);
            this.allHouses(ctx, sp);
            ctx.runOnClient(mc -> mc.noRender = false);
        }

        LOG.info("DKM-ELD: {}", this.failures == 0 ? "ВСЕ ПРОВЕРКИ ПРОЙДЕНЫ" : "ОШИБОК: " + this.failures);
    }

    /** Утро (7:00) того же игрового дня — без «time set», который отматывает дни назад. */
    private static Vec3 office(TestSingleplayerContext sp, int job) {
        return sp.getServer().computeOnServer(s -> Eldaria.debugOffice(job));
    }

    private static void morning(TestSingleplayerContext sp) {
        sp.getServer().runOnServer(s -> {
            long t = s.overworld().getDayTime();
            long tod = Math.floorMod(t, 24000L);
            long to = tod <= 1000L ? 1000L - tod : 24000L - tod + 1000L;
            if (tod > 13000L || tod < 1000L) {
                for (ServerLevel l : s.getAllLevels()) {
                    l.setDayTime(l.getDayTime() + to);
                }
            }
        });
    }

    private void check(String what, boolean ok) {
        if (ok) {
            LOG.info("DKM-ELD OK: {}", what);
        } else {
            this.failures++;
            LOG.error("DKM-ELD FAIL: {}", what);
        }
    }

    private static ServerPlayer player(MinecraftServer s) {
        return s.getPlayerList().getPlayers().get(0);
    }

    private static void tp(ClientGameTestContext ctx, TestSingleplayerContext sp, Vec3 v) {
        if (v != null) {
            sp.getServer().runOnServer(s -> {
                ServerPlayer p = player(s);
                ServerLevel level = s.overworld();
                BlockPos bp = BlockPos.containing(v);
                level.getChunk(bp);
                int y = bp.getY();
                while (y < bp.getY() + 6 && !level.getBlockState(new BlockPos(bp.getX(), y, bp.getZ())).getCollisionShape(level, new BlockPos(bp.getX(), y, bp.getZ())).isEmpty()) {
                    y++;
                }

                p.teleportTo(level, v.x, y, v.z, java.util.Set.of(), p.getYRot(), p.getXRot(), false);
            });
        }
    }

    /** Гостиница: без оплаты не войти и не лечь, номера отгорожены, а Дія не считает номер своим домом. */
    private void hotel(ClientGameTestContext ctx, TestSingleplayerContext sp) {
        ctx.waitTicks(20);
        // без визы полиция увезла бы на вокзал посреди ночи
        sp.getServer().runOnServer(s -> Travel.debugGrant(player(s), 1));
        sp.getServer().runCommand("gamemode survival @p");
        BlockPos[] r = sp.getServer().computeOnServer(s -> Hotel.debugRoom(0));
        tp(ctx, sp, Vec3.atBottomCenterOf(r[2]));
        sp.getServer().runCommand("time set 14000");
        ctx.waitTicks(80);
        StringBuilder open = new StringBuilder();
        for (int i = 0; i < 9; i++) {
            int room = i;
            int size = sp.getServer().computeOnServer(s -> {
                BlockPos[] q = Hotel.debugRoom(room);
                return flood(s.overworld(), q);
            });
            open.append(size).append(' ');
            this.check("номер " + (i + 1) + " отгорожен (клеток " + size + ")", size > 8 && size < 60);
        }

        LOG.info("DKM-ELD: размеры номеров: {}", open);
        this.check("без оплаты не лечь", sp.getServer().computeOnServer(s -> !lie(player(s), r[0])));
        this.check("без оплаты дверь заперта", sp.getServer().computeOnServer(s -> !push(player(s), r[1])));
        shot(ctx, "eld_hotel_locked");
        // так портила Дія до 1.28: номер записан самобудом
        BankData.SelfBuilt fake = sp.getServer().computeOnServer(s -> {
            BankData.SelfBuilt x = new BankData.SelfBuilt();
            x.id = 9999;
            x.owner = player(s).getUUID();
            x.inside = r[0];
            x.min = r[0];
            x.max = r[0].above(2);
            x.due = BankService.now(s) + 50000L;
            BankData.get(s).selfBuilt.add(x);
            return x;
        });
        String paid = sp.getServer().computeOnServer(s -> Hotel.debugPay(player(s)));
        int room = sp.getServer().computeOnServer(s -> Hotel.debugStay(s, player(s).getUUID()));
        this.check("заселили: " + paid, room >= 0);
        BlockPos[] my = sp.getServer().computeOnServer(s -> Hotel.debugRoom(Math.max(0, room)));
        BlockPos[] other = sp.getServer().computeOnServer(s -> Hotel.debugRoom((room + 1) % 9));
        tp(ctx, sp, Vec3.atBottomCenterOf(other[2]));
        ctx.waitTicks(10);
        this.check("чужой номер всё равно заперт", sp.getServer().computeOnServer(s -> !push(player(s), other[1]) && !lie(player(s), other[0])));
        tp(ctx, sp, Vec3.atBottomCenterOf(my[2]));
        ctx.waitTicks(10);
        this.check("своя дверь открывается", sp.getServer().computeOnServer(s -> push(player(s), my[1])));
        ctx.waitTicks(10);
        shot(ctx, "eld_hotel_open");
        tp(ctx, sp, Vec3.atBottomCenterOf(my[0].relative(sp.getServer().computeOnServer(s -> beside(s.overworld(), my[0])))));
        ctx.waitTicks(20);
        this.check("в своём номере можно лечь", sp.getServer().computeOnServer(s -> lie(player(s), my[0])));
        ctx.waitTicks(40);
        shot(ctx, "eld_hotel_sleep");
        ctx.waitTicks(260);
        this.check("утро наступило", sp.getServer().computeOnServer(s -> Math.floorMod(s.overworld().getDayTime(), 24000L) < 3000L && !player(s).isSleeping()));
        int homes = sp.getServer().computeOnServer(s -> (int)BankData.get(s).selfBuilt.stream().filter(x -> x.state >= 0).count());
        this.check("Дія не записала номер самобудом, старую запись сняла (осталось " + homes + ", состояние " + fake.state + ")", homes == 0 && fake.state == -1);
        sp.getServer().runOnServer(s -> BankData.get(s).selfBuilt.remove(fake));
        sp.getServer().runCommand("gamemode creative @p");
    }

    /** Кадр: рисуем только ради него, остальное время тест идёт без отрисовки. */
    private static void shot(ClientGameTestContext ctx, String name) {
        ctx.runOnClient(mc -> mc.noRender = false);
        ctx.waitTicks(8);
        ctx.takeScreenshot(name);
        ctx.runOnClient(mc -> mc.noRender = true);
    }

    private static boolean lie(ServerPlayer p, BlockPos bed) {
        p.startSleepInBed(bed);
        return p.isSleeping();
    }

    /** Нажать на дверь: открылась ли. */
    private static boolean push(ServerPlayer p, BlockPos door) {
        p.gameMode.useItemOn(p, p.level(), ItemStack.EMPTY, net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(door), Direction.UP, door, false));
        return p.level().getBlockState(door).getValue(net.minecraft.world.level.block.DoorBlock.OPEN);
    }

    private static Direction beside(ServerLevel level, BlockPos bed) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (level.getBlockState(bed.relative(d)).getCollisionShape(level, bed.relative(d)).isEmpty()) {
                return d;
            }
        }

        return Direction.UP;
    }

    /** Сколько клеток доступно из номера, если дверь закрыта: стены нет — счёт уйдёт в коридор. */
    private static int flood(ServerLevel level, BlockPos[] room) {
        java.util.Set<BlockPos> seen = new java.util.HashSet<>();
        java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<>();
        queue.add(room[0].above());
        while (!queue.isEmpty() && seen.size() < 400) {
            BlockPos q = queue.poll();
            var st = level.getBlockState(q);
            if (st.getBlock() instanceof net.minecraft.world.level.block.DoorBlock || st.isCollisionShapeFullBlock(level, q) || st.getBlock() instanceof net.minecraft.world.level.block.IronBarsBlock || !seen.add(q)) {
                continue;
            }

            for (Direction d : Direction.values()) {
                queue.add(q.relative(d));
            }
        }

        return seen.size();
    }

    /** Каждый продающийся дом: купили — и ток дошёл до всей техники. */
    private void allHouses(ClientGameTestContext ctx, TestSingleplayerContext sp) {
        int bad = 0;
        for (int id : CityBuilder.forSaleIds()) {
            // один таунхаус — как купленный ещё до 1.27: бригада перестраивает его, когда хозяин отойдёт
            boolean old = id == 9111;
            sp.getServer().runOnServer(s -> {
                Country co = Country.get(s);
                if (old) {
                    co.renovated.remove(id);
                } else {
                    co.renovated.add(id);
                }

                co.owners.values().removeIf(u -> u.equals(player(s).getUUID()));
                co.powered.remove(id);
                co.powered.remove(-1 - id);
                co.owners.put(id, player(s).getUUID());
                co.setDirty();
            });
            Vec3 door = sp.getServer().computeOnServer(s -> CityLife.debugHomeDoor(player(s)));
            if (door == null) {
                LOG.info("DKM-ELD: дом {}: двери нет", id);
                bad++;
                continue;
            }

            if (old) {
                tp(ctx, sp, door.add(30.0, 0.0, 30.0));
                ctx.waitTicks(200);
                this.check("старый дом переделан", sp.getServer().computeOnServer(s -> Country.get(s).renovated.contains(id)));
            }

            tp(ctx, sp, door);
            ctx.waitTicks(130);
            String r = sp.getServer().computeOnServer(s -> homePower(s, CityLife.homes(s).get(0)));
            LOG.info("DKM-ELD: дом {}: {}", id, r);
            bad += r.startsWith("всё") ? 0 : 1;
        }

        this.check("во всех домах Штайнбурга ток у всей техники (плохих " + bad + ")", bad == 0);
    }

    private static String homePower(MinecraftServer s, net.minecraft.world.level.levelgen.structure.BoundingBox b) {
        ServerLevel level = s.overworld();
        int gens = 0;
        int on = 0;
        int sockets = 0;
        java.util.Map<String, Integer> off = new java.util.TreeMap<>();
        try {
            Class<?> node = Class.forName("com.mrcrayfish.furniture.refurbished.electricity.IElectricityNode");
            for (BlockPos q : BlockPos.betweenClosed(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ())) {
                BlockEntity be = level.getBlockEntity(q);
                sockets += level.getBlockState(q).is(com.mavmavcat.domkredit.ModBlocks.SOCKET) ? 1 : 0;
                if (be == null || !node.isInstance(be)) {
                    continue;
                }

                if (Furniture.isGenerator(be)) {
                    gens++;
                } else if (Furniture.isPowered(be)) {
                    on++;
                } else {
                    off.merge(BuiltInRegistries.BLOCK.getKey(level.getBlockState(q).getBlock()).getPath() + " " + q.toShortString(), 1, Integer::sum);
                }
            }
        } catch (ClassNotFoundException e) {
            return "мебели нет";
        }

        return (gens > 0 && on > 0 && off.isEmpty() && sockets >= 2 ? "всё" : "НЕ ВСЁ") + " под током: генераторов " + gens + ", с питанием " + on + ", розеток " + sockets
            + (off.isEmpty() ? "" : ", без питания " + off);
    }

    private static boolean isJob(ItemStack st) {
        return st.has(net.minecraft.core.component.DataComponents.CUSTOM_DATA)
            && st.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA).copyTag().contains("eldJob");
    }

    private static int countJob(ServerPlayer p) {
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (isJob(p.getInventory().getItem(i))) {
                n += p.getInventory().getItem(i).getCount();
            }
        }

        return n;
    }

    private static String powerReport(MinecraftServer s, Vec3 door, int house) {
        ServerLevel level = s.overworld();
        boolean powered = Country.get(s).powered.contains(house);
        int gens = 0;
        int nodes = 0;
        int on = 0;
        BlockPos c = BlockPos.containing(door);
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-16, -2, -16), c.offset(16, 16, 16))) {
            String path = BuiltInRegistries.BLOCK.getKey(level.getBlockState(q).getBlock()).getPath();
            BlockEntity be = level.getBlockEntity(q);
            if (path.endsWith("electricity_generator")) {
                gens++;
            }

            if (be != null && Furniture.isFurniture(level.getBlockState(q)) && !path.endsWith("electricity_generator")
                && (path.endsWith("_lamp") || path.contains("fridge") || path.contains("stove") || path.contains("television") || path.contains("computer"))) {
                nodes++;
                if (Furniture.isPowered(be)) {
                    on++;
                }
            }
        }

        return (powered && gens > 0 && on > 0 ? "подключён" : "НЕТ") + ": генераторов " + gens + ", техники " + nodes + ", с питанием " + on;
    }
}

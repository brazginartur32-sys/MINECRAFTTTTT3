package com.mavmavcat.domkredit.test;

import com.mavmavcat.domkredit.ModBlocks;
import com.mavmavcat.domkredit.ModItems;
import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.bank.Wallet;
import com.mavmavcat.domkredit.bank.OreExchange;
import com.mavmavcat.domkredit.bank.UtilityService;
import com.mavmavcat.domkredit.car.CarEntity;
import com.mavmavcat.domkredit.car.CarType;
import com.mavmavcat.domkredit.diia.DiiaService;
import com.mavmavcat.domkredit.entity.CollectorEntity;
import com.mavmavcat.domkredit.food.FoodService;
import com.mavmavcat.domkredit.house.Blueprint;
import com.mavmavcat.domkredit.house.BuildManager;
import com.mavmavcat.domkredit.house.Furniture;
import com.mavmavcat.domkredit.house.HouseType;
import com.mavmavcat.domkredit.market.Coin;
import com.mavmavcat.domkredit.market.MarketData;
import com.mavmavcat.domkredit.market.MarketService;
import com.mavmavcat.domkredit.power.Battery;
import com.mavmavcat.domkredit.power.DtekService;
import com.mavmavcat.domkredit.power.PowerGrid;
import com.mavmavcat.domkredit.power.SocketBlock;
import com.mavmavcat.domkredit.power.SocketBlockEntity;
import com.mavmavcat.domkredit.shop.FurnitureService;
import com.mavmavcat.domkredit.work.JobService;
import com.mavmavcat.domkredit.work.JobType;
import com.mavmavcat.domkredit.work.SaleService;
import com.mavmavcat.domkredit.work.ScrapService;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Домашние механики подряд (включается -Ddkm.mechTest): дом из банка (стройка, генератор, розетки), отключение ДТЕК,
 * зарядка телефона, коммуналка, регистрация своего дома в Дії, биржа, кредит и коллектор, машина, работа, хлам,
 * обмен руд, продажа дома, доставка еды и мебели.
 */
public class MechanicsClientGameTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("DKM-MECH");
    private int failures;
    private ClientGameTestContext ctx;
    private TestSingleplayerContext sp;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        if (System.getProperty("dkm.mechTest") == null) {
            return;
        }

        this.ctx = ctx;
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            this.sp = sp;
            ctx.waitTicks(200); // пока сервер занят планом мира, штатное ожидание чанков не дожидается
            this.part("дом и электричество", this::house);
            this.part("Дія", this::diia);
            this.part("биржа", this::market);
            this.part("кредит", this::loan);
            this.part("машина", this::car);
            this.part("работа", this::jobs);
            this.part("доставка", this::delivery);
            LOG.info("DKM-MECH: ГОТОВО, ошибок {}", this.failures);
        }

        if (this.failures > 0) {
            throw new AssertionError("ошибок в механиках: " + this.failures);
        }
    }

    private void part(String name, Runnable r) {
        LOG.info("DKM-MECH: --- {}", name);
        try {
            r.run();
        } catch (RuntimeException | AssertionError e) {
            this.failures++;
            LOG.error("DKM-MECH: ОШИБКА в части «" + name + "»", e);
        }
    }

    private void check(String what, boolean ok) {
        if (ok) {
            LOG.info("DKM-MECH: ок — {}", what);
        } else {
            this.failures++;
            LOG.error("DKM-MECH: ОШИБКА — {}", what);
        }
    }

    private <T> T on(Function<ServerPlayer, T> f) {
        return this.sp.getServer().computeOnServer(s -> f.apply(s.getPlayerList().getPlayers().get(0)));
    }

    private void time(long ticks) {
        this.on(p -> {
            ServerLevel l = p.level().getServer().overworld();
            l.setDayTime(l.getDayTime() + ticks);
            return null;
        });
        this.ctx.waitTicks(45);
    }

    private static void money(ServerPlayer p, Item item, int n) {
        p.getInventory().clearContent();
        BankService.give(p, new ItemStack(item, n));
    }

    private static void go(ServerPlayer p, double x, double y, double z) {
        p.level().getChunk(BlockPos.containing(x, y, z));
        p.teleportTo(p.level(), x, y, z, java.util.Set.of(), p.getYRot(), p.getXRot(), false);
    }

    private static BlockPos ground(ServerPlayer p, int x, int z) {
        p.level().getChunk(x >> 4, z >> 4);
        return new BlockPos(x, p.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
    }

    private static UseOnContext click(ServerPlayer p, BlockPos pos) {
        return new UseOnContext(p, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
    }

    private int houseId = -1;

    private static BoundingBox box(ServerPlayer p, int id) {
        BankData.OwnedHouse h = BankData.get(p.level().getServer()).house(id);
        return BuildManager.bounds(HouseType.byId(h.type).blueprint(h.furnished), h.origin, h.rotation);
    }

    private static List<BlockPos> find(ServerPlayer p, int id, java.util.function.Predicate<BlockState> what) {
        BoundingBox b = box(p, id);
        List<BlockPos> out = new ArrayList<>();
        for (BlockPos q : BlockPos.betweenClosed(b.minX() - 1, b.minY(), b.minZ() - 1, b.maxX() + 1, b.maxY(), b.maxZ() + 1)) {
            if (what.test(p.level().getBlockState(q))) {
                out.add(q.immutable());
            }
        }

        return out;
    }

    private static boolean generator(ServerPlayer p, int id) {
        for (BlockPos q : find(p, id, Furniture::isFurniture)) {
            BlockEntity be = p.level().getBlockEntity(q);
            if (Furniture.isGenerator(be)) {
                return Furniture.generatorEnabled(be);
            }
        }

        return false;
    }

    private static int powered(ServerPlayer p, int id) {
        int n = 0;
        for (BlockPos q : find(p, id, Furniture::isFurniture)) {
            BlockEntity be = p.level().getBlockEntity(q);
            if (be != null && !Furniture.isGenerator(be) && Furniture.isPowered(be)) {
                n++;
            }
        }

        return n;
    }

    // ===== дом, генератор, ДТЕК, коммуналка =====

    private void house() {
        for (HouseType type : new HouseType[]{HouseType.byIndex(0), HouseType.byIndex(4)}) {
            String bought = this.on(p -> {
                p.getInventory().clearContent();
                com.mavmavcat.domkredit.bank.Wallet.earn(p, type.price(true) + 200, "проверка");
                return BankService.buy(p, type, true, 0, 0, -1);
            });
            int id = this.on(p -> BankData.get(p.level().getServer()).houses.get(BankData.get(p.level().getServer()).houses.size() - 1).id);
            this.check("куплен «" + type.title + "»: " + bought, bought.startsWith("Поздравляем"));
            String placed = "";
            for (int i = 0; i < 24 && !this.on(p -> BankData.get(p.level().getServer()).house(id).placed); i++) {
                int x = 90 + 37 * (i % 6);
                int z = 70 + 41 * (i / 6) + type.ordinal() * 30;
                placed = this.on(p -> {
                    BlockPos g = ground(p, x, z);
                    go(p, x + 0.5, g.getY() + 1, z - 3.5);
                    ItemStack deed = ItemStack.EMPTY;
                    for (int k = 0; k < p.getInventory().getContainerSize(); k++) {
                        if (p.getInventory().getItem(k).is(ModItems.HOUSE_DEED)) {
                            deed = p.getInventory().getItem(k);
                        }
                    }

                    p.getInventory().clearContent();
                    p.setItemInHand(InteractionHand.MAIN_HAND, deed);
                    deed.useOn(click(p, g));
                    return x + "," + z + " " + p.getMainHandItem().useOn(click(p, g));
                });
                this.ctx.waitTicks(2);
            }

            this.check("дом поставлен: " + placed, this.on(p -> BankData.get(p.level().getServer()).house(id).placed));
            for (int i = 0; i < 120 && this.on(p -> BuildManager.isBuilding(id)); i++) {
                this.ctx.waitTicks(20);
            }

            this.ctx.waitTicks(60);
            int damage = this.on(p -> BuildManager.damage(p.level(), BankData.get(p.level().getServer()).house(id)));
            this.check("дом построен целиком (отличий " + damage + ")", damage == 0);
            List<BlockPos> sockets = this.on(p -> find(p, id, s -> s.is(ModBlocks.SOCKET)));
            this.check("розеток " + sockets.size(), !sockets.isEmpty());
            this.check("генератор работает", this.on(p -> generator(p, id)));
            int on = this.on(p -> powered(p, id));
            this.check("техника под током: " + on, on > 0);
            if (sockets.isEmpty()) {
                continue;
            }

            BlockPos sock = sockets.get(0);
            this.check("в розетке ток", this.on(p -> PowerGrid.at(p.level(), sock)) == PowerGrid.State.ON);
            this.on(p -> {
                BlockPos in = sock.relative(p.level().getBlockState(sock).getValue(SocketBlock.FACING));
                go(p, in.getX() + 0.5, in.getY(), in.getZ() + 0.5);
                p.level().setBlock(sock, p.level().getBlockState(sock).setValue(SocketBlock.CHARGER, true), 3);
                ItemStack phone = new ItemStack(ModItems.PHONE);
                Battery.set(phone, 20000);
                ((SocketBlockEntity)p.level().getBlockEntity(sock)).put(phone);
                return null;
            });
            this.ctx.waitTicks(100);
            int c1 = this.on(p -> Battery.get(((SocketBlockEntity)p.level().getBlockEntity(sock)).device()));
            this.check("телефон в розетке заряжается: 20000 → " + c1, c1 > 20000);

            // отключение по графику
            this.on(p -> {
                DtekService.debugAnnounce(p.level().getServer(), 2);
                DtekService.debugShift(p.level().getServer(), -40L);
                return null;
            });
            this.ctx.waitTicks(80);
            boolean out = this.on(p -> DtekService.outageNow(p.level().getServer()));
            this.check("отключение ДТЕК идёт", out);
            this.check("в розетке тока нет", this.on(p -> PowerGrid.at(p.level(), sock)) == PowerGrid.State.OUTAGE);
            this.check("генератор стоит", !this.on(p -> generator(p, id)));
            int c2 = this.on(p -> Battery.get(((SocketBlockEntity)p.level().getBlockEntity(sock)).device()));
            this.ctx.waitTicks(60);
            int c3 = this.on(p -> Battery.get(((SocketBlockEntity)p.level().getBlockEntity(sock)).device()));
            this.check("без света телефон не заряжается: " + c2 + " → " + c3, c3 <= c2);
            this.on(p -> {
                DtekService.debugClear(p.level().getServer());
                return null;
            });
            this.ctx.waitTicks(200);
            this.check("после отключения ток вернулся", this.on(p -> PowerGrid.at(p.level(), sock)) == PowerGrid.State.ON && this.on(p -> generator(p, id)));
            int back = this.on(p -> powered(p, id));
            this.check("техника снова под током: " + back + " из " + on, back >= on);

            // коммуналка: счёт, сутки, отключение, оплата
            this.time(24000L * 11L);
            int owed = this.on(p -> BankData.get(p.level().getServer()).house(id).utilOwed);
            this.check("пришёл счёт ЖКХ: " + owed, owed > 0);
            this.time(24100L);
            this.ctx.waitTicks(120);
            this.check("за неуплату отключили", this.on(p -> BankData.get(p.level().getServer()).house(id).utilOff));
            this.check("розетка молчит", this.on(p -> PowerGrid.at(p.level(), sock)) == PowerGrid.State.UNPAID);
            this.check("генератор выключен за долг", !this.on(p -> generator(p, id)));
            String paid = this.on(p -> {
                p.getInventory().clearContent();
                return UtilityService.pay(p, -1);
            });
            this.ctx.waitTicks(120);
            this.check("оплачено (" + paid + "), свет дали", this.on(p -> PowerGrid.at(p.level(), sock)) == PowerGrid.State.ON && this.on(p -> generator(p, id)));
            // пауза: уехал — дом тёмный, счета не идут; вернулся — долг списан, счёт заново
            this.time(24000L * 4L);
            String pause = this.on(p -> UtilityService.pause(p, id));
            this.ctx.waitTicks(80);
            int kept = this.on(p -> BankData.get(p.level().getServer()).house(id).utilOwed);
            this.check("пауза (" + pause + "): в доме темно, накопилось " + kept, kept > 0 && this.on(p -> PowerGrid.at(p.level(), sock)) == PowerGrid.State.PAUSED && !this.on(p -> generator(p, id)));
            this.time(24000L * 20L);
            this.ctx.waitTicks(80);
            this.check("за 20 дней паузы новых счетов нет", this.on(p -> BankData.get(p.level().getServer()).house(id).utilOwed) == kept);
            int purse = this.on(com.mavmavcat.domkredit.bank.Wallet::have);
            String resume = this.on(p -> UtilityService.pause(p, id));
            this.ctx.waitTicks(120);
            int took = purse - this.on(com.mavmavcat.domkredit.bank.Wallet::have);
            this.check("вернулся (" + resume + "): списано " + took, took == kept && this.on(p -> BankData.get(p.level().getServer()).house(id).utilOwed) == 0 && this.on(p -> PowerGrid.at(p.level(), sock)) == PowerGrid.State.ON && this.on(p -> generator(p, id)));
            this.houseId = id;
        }

        // продажа последнего дома банку
        int id = this.houseId;
        this.on(p -> {
            BoundingBox b = box(p, id);
            go(p, b.minX() - 3.0, b.minY() + 1, b.minZ() - 3.0);
            return null;
        });
        String call = this.on(p -> SaleService.callAppraiser(p, id));
        String report = this.on(p -> SaleService.finishAppraisal(p, id));
        this.check("оценщик: " + call + " / " + report, report.contains("Моя оценка"));
        BankData.Sale sale = this.on(p -> BankData.get(p.level().getServer()).sale(id));
        int before = this.on(p -> {
            p.getInventory().clearContent();
            return sale.value;
        });
        int had = this.on(com.mavmavcat.domkredit.bank.Wallet::have);
        String sold = this.on(p -> SaleService.sellToBank(p, id));
        int got = this.on(com.mavmavcat.domkredit.bank.Wallet::have) - had;
        this.check("дом продан банку (" + sold + "): " + got + " из " + before, got == Math.max(1, (int)Math.floor(before * 0.65)));
    }

    // ===== свой дом =====

    private void hut(ServerPlayer p, BlockPos c, boolean roof) {
        ServerLevel l = p.level();
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) {
                for (int y = 0; y <= 5; y++) {
                    boolean wall = Math.abs(x) == 4 || Math.abs(z) == 4;
                    BlockState s = y == 0 || wall && y < 5 || y == 5 && roof ? Blocks.OAK_PLANKS.defaultBlockState() : Blocks.AIR.defaultBlockState();
                    l.setBlock(c.offset(x, y, z), s, 3);
                }
            }
        }

        l.setBlock(c.offset(4, 2, 0), Blocks.GLASS.defaultBlockState(), 3);
        l.setBlock(c.offset(0, 1, -4), Blocks.OAK_DOOR.defaultBlockState(), 2);
        l.setBlock(c.offset(0, 2, -4), Blocks.OAK_DOOR.defaultBlockState().setValue(net.minecraft.world.level.block.DoorBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER), 2);
        l.setBlock(c.offset(-2, 1, 2), Blocks.RED_BED.defaultBlockState(), 2);
        l.setBlock(c.offset(-2, 1, 1), Blocks.RED_BED.defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD), 2);
        l.setBlock(c.offset(2, 1, 2), Blocks.TORCH.defaultBlockState(), 3);
    }

    private void diia() {
        BlockPos c = this.on(p -> ground(p, -90, 140));
        this.on(p -> {
            this.hut(p, c, false);
            go(p, c.getX() + 0.5, c.getY() + 1, c.getZ() + 0.5);
            return null;
        });
        this.ctx.waitTicks(5);
        String open = this.on(DiiaService::apply);
        this.check("дом без крыши не регистрируют: " + open, open.startsWith("Відмовлено"));
        this.on(p -> {
            this.hut(p, c, true);
            return null;
        });
        this.ctx.waitTicks(5);
        String ok = this.on(DiiaService::apply);
        this.check("заявка на свой дом: " + ok, ok.startsWith("Заяву створено"));
        List<BankData.SelfBuilt> list = this.on(p -> BankData.get(p.level().getServer()).selfBuilt);
        if (list.isEmpty()) {
            return;
        }

        BankData.SelfBuilt s = list.get(list.size() - 1);
        this.check("площадь " + s.area + " и объём " + s.volume, s.area == 49 || s.area >= 45 && s.volume > 150);
        String fee = this.on(p -> {
            money(p, Items.GOLD_INGOT, 10);
            return DiiaService.payFee(p, s.id);
        });
        String copies = this.on(p -> {
            BankService.give(p, new ItemStack(Items.PAPER, 5));
            return DiiaService.submitCopies(p, s.id);
        });
        this.check("держмито и копии: " + fee + " / " + copies, s.state == 3);
        for (int i = 0; i < 8 && s.state < 5; i++) {
            this.time(24000L);
            if (s.state == 4) {
                this.on(p -> DiiaService.payExtraCert(p, s.id));
            }
        }

        this.check("назначен осмотр (состояние " + s.state + ")", s.state >= 5);
        this.time(12100L);
        this.check("инспектор выехал (состояние " + s.state + ")", s.state == 6);
        String act = this.on(p -> DiiaService.finishInspection(p, s.id));
        this.check("осмотр: " + act, s.state == 8);
        String cert = this.on(p -> DiiaService.takeCertificate(p, s.id));
        this.check("свидетельство: " + cert, s.state == 9);
        this.ctx.waitTicks(30);
        this.check("в своём доме есть электричество", this.on(p -> PowerGrid.at(p.level(), c.above())) == PowerGrid.State.ON);
    }

    // ===== биржа =====

    private void market() {
        MarketData d = this.on(p -> MarketData.get(p.level().getServer()));
        this.on(p -> {
            money(p, Items.DIAMOND, 300);
            return null;
        });
        String dep = this.on(p -> MarketService.deposit(p, 2, 200));
        this.check(dep, this.on(p -> BankService.count(p, Items.DIAMOND)) == 100 && this.on(p -> d.account(p.getUUID()).balance[2]) == 200.0);
        String buy = this.on(p -> MarketService.buy(p, Coin.BLOCK, 2, 50));
        this.check(buy, buy.startsWith("Куплено") && Math.abs(this.on(p -> d.account(p.getUUID()).balance[2]) - 150.0) < 1.0E-6);
        String sell = this.on(p -> MarketService.sell(p, Coin.BLOCK, 2, 100));
        double after = this.on(p -> d.account(p.getUUID()).balance[2]);
        this.check(sell + " — на балансе " + after, after > 195.0 && after < 201.0);
        String lng = this.on(p -> MarketService.open(p, Coin.BALM, 2, 20, 1, true));
        this.check(lng, lng.startsWith("Лонг открыт"));
        long s0 = this.on(p -> (long)d.sec);
        double p0 = this.on(p -> MarketService.price(d, Coin.BALM));
        long t0 = System.nanoTime();
        this.ctx.waitTicks(200);
        long s1 = this.on(p -> (long)d.sec);
        double real = (System.nanoTime() - t0) / 1.0E9;
        double p1 = this.on(p -> MarketService.price(d, Coin.BALM));
        this.check(String.format("биржа идёт по часам: %d с рынка за %.1f с", s1 - s0, real), Math.abs(s1 - s0 - real) <= 2.0);
        this.check("курс живой: " + p0 + " → " + p1, p0 != p1);
        // тяжёлый сервер: тик по четверти секунды — рынок всё равно успевает
        long s2 = this.on(p -> (long)d.sec);
        t0 = System.nanoTime();
        for (int i = 0; i < 24; i++) {
            this.on(p -> {
                try {
                    Thread.sleep(250L);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }

                return null;
            });
            this.ctx.waitTick();
        }

        long s3 = this.on(p -> (long)d.sec);
        real = (System.nanoTime() - t0) / 1.0E9;
        this.check(String.format("на тормозящем сервере: %d с рынка за %.1f с", s3 - s2, real), Math.abs(s3 - s2 - real) <= 2.5);
        String close = this.on(p -> MarketService.close(p, d.account(p.getUUID()).positions.get(0).id));
        this.check(close, close.startsWith("Позиция закрыта"));
        int whole = this.on(p -> (int)Math.floor(d.account(p.getUUID()).balance[2]));
        String out = this.on(p -> MarketService.withdraw(p, 2, -1));
        this.check(out, this.on(p -> BankService.count(p, Items.DIAMOND)) == 100 + whole);
        String swap = this.on(p -> {
            money(p, Items.EMERALD, 10);
            return OreExchange.swap(p, 3, 1, 10);
        });
        int gold = this.on(p -> BankService.count(p, Items.GOLD_INGOT));
        this.check("обмен 10 изумрудов на золото: " + swap + " → " + gold, gold == 58);
    }

    // ===== кредит =====

    private void loan() {
        String got = this.on(p -> {
            p.getInventory().clearContent();
            return BankService.buyCar(p, CarType.byIndex(0), 6, 5);
        });
        List<BankData.Loan> loans = this.on(p -> BankData.get(p.level().getServer()).loans);
        this.check("машина в кредит: " + got, !loans.isEmpty() && got.contains("ваша"));
        BankData.Loan loan = loans.get(loans.size() - 1);
        String no = this.on(p -> {
            p.getInventory().clearContent();
            Wallet.of(p).kredo = 0;
            return BankService.pay(p, loan.id, false);
        });
        this.check("без денег не платится: " + no, no.startsWith("Не хватает") && loan.paymentsMade == 0);
        String yes = this.on(p -> {
            Wallet.earn(p, loan.amountDueNow(), "тест");
            return BankService.pay(p, loan.id, false);
        });
        this.check("платёж: " + yes, loan.paymentsMade == 1 && this.on(p -> Wallet.have(p)) == 0);
        long left = this.on(p -> loan.nextDue - BankService.now(p.level().getServer()));
        this.time(left + 100L);
        this.ctx.waitTicks(60);
        this.check("просрочка: пеня " + loan.penalty, loan.penalty > 0);
        int collectors = this.on(p -> p.level().getEntitiesOfClass(CollectorEntity.class, p.getBoundingBox().inflate(100.0)).size());
        this.check("коллектор пришёл: " + collectors, collectors == 1);
        for (int i = 0; i < 6 && !loan.closed && !loan.seized; i++) {
            this.time(24000L);
        }

        boolean mine = this.on(p -> BankData.get(p.level().getServer()).cars.stream().anyMatch(c -> c.id == loan.carId));
        this.check("машину изъяли за долг (изъято " + loan.seized + ", закрыт " + loan.closed + ", машина у игрока " + mine + ")", (loan.closed || loan.seized) && !mine);
    }

    // ===== машина =====

    private void car() {
        CarType type = CarType.byIndex(0);
        String got = this.on(p -> {
            money(p, HouseType.currencyItem(type.currency), type.price);
            return BankService.buyCar(p, type, 0, 0);
        });
        this.check("машина за наличные: " + got, got.contains("ваша"));
        String out = this.on(p -> {
            BlockPos g = ground(p, -60, 200);
            go(p, g.getX() + 0.5, g.getY() + 1, g.getZ() - 4.5);
            for (int k = 0; k < p.getInventory().getContainerSize(); k++) {
                ItemStack s = p.getInventory().getItem(k);
                if (s.is(ModItems.CAR_KEYS)) {
                    p.getInventory().clearContent();
                    p.setItemInHand(InteractionHand.MAIN_HAND, s);
                    break;
                }
            }

            return String.valueOf(p.getMainHandItem().useOn(click(p, g)));
        });
        this.ctx.waitTicks(10);
        List<? extends CarEntity> cars = this.on(p -> p.level().getEntitiesOfClass(CarEntity.class, p.getBoundingBox().inflate(16.0)));
        this.check("машина выехала (" + out + "): " + cars.size(), cars.size() == 1);
        if (!cars.isEmpty()) {
            this.on(p -> {
                p.setShiftKeyDown(true);
                cars.get(0).interact(p, InteractionHand.MAIN_HAND);
                p.setShiftKeyDown(false);
                return null;
            });
            this.ctx.waitTicks(5);
            this.check("машина убрана в ключи", this.on(p -> BankService.count(p, ModItems.CAR_KEYS)) == 1 && cars.get(0).isRemoved());
        }
    }

    // ===== работа, хлам =====

    private void jobs() {
        int card = this.on(p -> Wallet.of(p).kredo);
        String wood = this.on(p -> {
            money(p, Items.OAK_LOG, 256);
            return JobService.take(p, JobType.byIndex(0));
        });
        this.check("лесоруб: " + wood, wood.startsWith("Готово") && this.on(p -> Wallet.of(p).kredo) == card + 40);
        String fugu = this.on(p -> {
            money(p, Items.COD, 6);
            BankService.give(p, new ItemStack(Items.PUFFERFISH, 6));
            return JobService.take(p, JobType.FISHER);
        });
        this.check("фугу рыбаку не засчитали: " + fugu, fugu.startsWith("Нужно"));
        String fish = this.on(p -> {
            BankService.give(p, new ItemStack(Items.SALMON, 6));
            return JobService.take(p, JobType.FISHER);
        });
        this.check("рыбак: " + fish, fish.startsWith("Готово"));
        String farm = this.on(p -> {
            money(p, Items.WHEAT, 64);
            return JobService.take(p, JobType.FARMER);
        });
        String hand = this.on(p -> JobService.handIn(p, JobType.FARMER));
        this.check("фермер: " + farm + " / " + hand, hand != null && hand.startsWith("Норма выполнена"));
        BankData.Work w = this.on(p -> BankData.get(p.level().getServer()).work(p.getUUID(), JobType.FARMER.id));
        this.on(p -> {
            p.getInventory().clearContent();
            return null;
        });
        int before = this.on(p -> Wallet.of(p).kredo);
        this.time(this.on(p -> w.due - BankService.now(p.level().getServer())) + 100L);
        this.ctx.waitTicks(40);
        this.check("зарплата фермера: " + (this.on(p -> Wallet.of(p).kredo) - before) + " ₭", this.on(p -> Wallet.of(p).kredo) == before + 170 && w.shiftsDone == 1);
        this.on(p -> JobService.quit(p, JobType.FARMER));
        this.check("уволился", !w.active);
        int purse = this.on(p -> Wallet.of(p).kredo);
        String scrap = this.on(p -> {
            money(p, Items.COBBLESTONE, 130);
            return ScrapService.sell(p, -1);
        });
        this.check("хлам: " + scrap, this.on(p -> Wallet.of(p).kredo) == purse + 4 && this.on(p -> BankService.count(p, Items.COBBLESTONE)) == 2);
    }

    // ===== еда и мебель =====

    private void delivery() {
        this.on(p -> {
            BlockPos g = ground(p, -60, 200);
            go(p, g.getX() + 0.5, g.getY() + 1, g.getZ() + 0.5);
            money(p, Items.COPPER_INGOT, 640);
            BankService.give(p, new ItemStack(Items.IRON_INGOT, 640));
            BankService.give(p, new ItemStack(Items.GOLD_INGOT, 640));
            return null;
        });
        String food = this.on(p -> FoodService.place(p, "2,0,1", true));
        this.check("еда: " + food, food.startsWith("Заказ принят"));
        String sofa = this.on(p -> FurnitureService.buy(p, 0, 0, 1, 0, 0));
        this.check("мебель: " + sofa, sofa.startsWith("Заказ оформлен"));
        for (int i = 0; i < 100 && (this.on(p -> FoodService.order(p.getUUID()) != null) || !this.on(p -> FurnitureService.orders(p.getUUID()).isEmpty())); i++) {
            this.ctx.waitTicks(20);
        }

        String dish = this.on(p -> {
            FoodService.Dish d = FoodService.menu().get(0);
            return BuiltInRegistries.ITEM.getKey(d.item()).getPath() + " " + BankService.count(p, d.item()) + " из " + d.count() * 2;
        });
        this.check("курьер принёс еду: " + dish, this.on(p -> BankService.count(p, FoodService.menu().get(0).item()) == FoodService.menu().get(0).count() * 2));
        this.check("грузчики привезли мебель", this.on(p -> FurnitureService.orders(p.getUUID()).isEmpty()));
    }
}

package com.mavmavcat.domkredit.test;

import com.mavmavcat.domkredit.ModItems;
import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.bank.Wallet;
import com.mavmavcat.domkredit.car.CarType;
import com.mavmavcat.domkredit.diia.DiiaService;
import com.mavmavcat.domkredit.food.FoodService;
import com.mavmavcat.domkredit.rail.CityLife;
import com.mavmavcat.domkredit.rail.Country;
import com.mavmavcat.domkredit.rail.RailConfig;
import com.mavmavcat.domkredit.rail.RailService;
import com.mavmavcat.domkredit.rail.RailTickets;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Кредо: карта, наличные, руда, сдача, обмен, цены за границей и перевод старых долгов. */
public class KredoClientGameTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("DKM");
    private ClientGameTestContext ctx;
    private TestSingleplayerContext sp;
    private int errors;

    private void check(String what, boolean ok) {
        LOG.info("DKM-KREDO: {} {}", ok ? "ок " : "ОШИБКА", what);
        this.errors += ok ? 0 : 1;
    }

    private <T> T on(Function<ServerPlayer, T> f) {
        return this.sp.getServer().computeOnServer(s -> f.apply(s.getPlayerList().getPlayers().get(0)));
    }

    private static void set(ServerPlayer p, int card, int taler) {
        p.getInventory().clearContent();
        Wallet.of(p).kredo = card;
        Wallet.of(p).taler = taler;
        Wallet.of(p).ore = true;
    }

    private static void give(ServerPlayer p, Item i, int n) {
        BankService.give(p, new ItemStack(i, n));
    }

    private static int copper(ServerPlayer p) {
        return BankService.count(p, Items.COPPER_INGOT);
    }

    @Override
    public void runTest(ClientGameTestContext c) {
        if (System.getProperty("dkm.kredoTest") == null) {
            return;
        }

        this.ctx = c;
        try (TestSingleplayerContext s = c.worldBuilder().setUseConsistentSettings(false).adjustSettings(w -> w.setSeed(System.getProperty("dkm.seed", "12345"))).create()) {
            this.sp = s;
            c.waitTicks(100);
            this.home();
            this.old();
            this.abroad();
            LOG.info("DKM-KREDO: ГОТОВО, ошибок {}", this.errors);
            if (this.errors > 0) {
                throw new AssertionError("ошибок: " + this.errors);
            }
        }
    }

    private void home() {
        // главное: изумруд на руках, на карте пусто — уходит только сумма, меди в карманах нет
        String r = this.on(p -> {
            set(p, 0, 0);
            give(p, Items.EMERALD, 1);
            return Wallet.pay(p, 9, "такси");
        });
        this.check("такси за 9 с одним изумрудом: " + r, r == null && this.on(p -> Wallet.of(p).kredo == 87 && copper(p) == 0 && BankService.count(p, Items.EMERALD) == 0));
        r = this.on(p -> Wallet.pay(p, 7, "еда"));
        this.check("дальше платит карта", r == null && this.on(p -> Wallet.of(p).kredo) == 80);
        r = this.on(p -> {
            set(p, 0, 0);
            give(p, Items.IRON_INGOT, 3);
            give(p, Items.DIAMOND, 1);
            give(p, Items.EMERALD, 1);
            return Wallet.pay(p, 40, "товар");
        });
        this.check("из руды взят один алмаз, а не изумруд: " + r, r == null
            && this.on(p -> BankService.count(p, Items.DIAMOND) == 0 && BankService.count(p, Items.EMERALD) == 1 && BankService.count(p, Items.IRON_INGOT) == 3 && Wallet.of(p).kredo == 8));
        r = this.on(p -> {
            set(p, 5, 0);
            give(p, Items.COPPER_INGOT, 4);
            return Wallet.pay(p, 10, "товар");
        });
        this.check("не хватает — ничего не взяли: " + r, r != null && this.on(p -> Wallet.of(p).kredo == 5 && copper(p) == 4));
        r = this.on(p -> {
            set(p, 0, 0);
            give(p, Items.COPPER_INGOT, 64);
            give(p, Items.IRON_INGOT, 64);
            give(p, Items.GOLD_INGOT, 64);
            return Wallet.pay(p, 9, "еда");
        });
        this.check("медью, железом и золотом не платят: " + r, r != null
            && this.on(p -> Wallet.of(p).kredo == 0 && copper(p) == 64 && BankService.count(p, Items.IRON_INGOT) == 64 && BankService.count(p, Items.GOLD_INGOT) == 64));
        r = this.on(p -> {
            set(p, 5, 0);
            give(p, Items.EMERALD, 1);
            Wallet.autoOre(p);
            return Wallet.pay(p, 10, "товар");
        });
        this.check("руда выключена — не трогаем: " + r, r != null && r.contains("96") && this.on(p -> BankService.count(p, Items.EMERALD)) == 1);
        // наличные: снять, заплатить, сдача, внести
        r = this.on(p -> {
            set(p, 1234, 0);
            return Wallet.withdraw(p, 1234);
        });
        this.check("банкомат: " + r, this.on(p -> Wallet.cash(p) == 1234 && Wallet.of(p).kredo == 0 && BankService.count(p, ModItems.KREDO_1000) == 1 && BankService.count(p, ModItems.KREDO_100) == 2
            && BankService.count(p, ModItems.KREDO_10) == 3 && BankService.count(p, ModItems.KREDO) == 4));
        r = this.on(p -> Wallet.pay(p, 215, "товар"));
        this.check("наличными со сдачей на карту: осталось " + this.on(p -> Wallet.cash(p) + " + " + Wallet.of(p).kredo), r == null && this.on(p -> Wallet.have(p)) == 1019);
        for (int sum = 1; sum <= 60; sum += 7) {
            int n = sum;
            int was = this.on(p -> Wallet.have(p));
            this.on(p -> Wallet.pay(p, n, "мелочь"));
            if (this.on(p -> Wallet.have(p)) != was - n) {
                this.check("сдача сошлась на " + n, false);
            }
        }

        int have = this.on(p -> Wallet.have(p));
        r = this.on(p -> Wallet.deposit(p));
        this.check("внесли: " + r, this.on(p -> Wallet.of(p).kredo == have && Wallet.cash(p) == 0));
        r = this.on(p -> Wallet.withdraw(p, 999999));
        this.check("больше, чем есть, не снять: " + r, this.on(p -> Wallet.of(p).kredo) == have);
        // руда: продать и купить без прибыли из воздуха
        r = this.on(p -> {
            set(p, 0, 0);
            give(p, Items.GOLD_INGOT, 10);
            give(p, Items.COPPER_INGOT, 30);
            return Wallet.sellOre(p, -1, -1);
        });
        this.check("продали руду: " + r, this.on(p -> Wallet.of(p).kredo) == 190);
        r = this.on(p -> Wallet.buyOre(p, 1, 11));
        this.check("купили 11 золота: " + r, this.on(p -> Wallet.of(p).kredo == 190 - 185 && BankService.count(p, Items.GOLD_INGOT) == 11));
        // талеры туда-обратно всегда в убыток
        r = this.on(p -> {
            set(p, 1000, 0);
            return Wallet.buyTalers(p, 100);
        });
        String back = this.on(p -> Wallet.sellTalers(p, -1));
        int left = this.on(p -> Wallet.of(p).kredo);
        this.check("талеры: " + r + " / " + back + " → " + left, left < 1000 && left > 900 && this.on(p -> Wallet.talers(p)) == 0);
        // магазины и штрафы — только кредо
        this.check("цены каталогов в кредо", FoodService.CURRENCY == Wallet.CUR && CarType.byIndex(0).currency == Wallet.CUR);
        r = this.on(p -> {
            set(p, 5000, 0);
            return BankService.goods(p, 0, 0, 0);
        });
        this.check("магазин: " + r, this.on(p -> Wallet.of(p).kredo) == 5000 - 90);
        r = this.on(p -> {
            set(p, 100, 0);
            BankData.get(p.level().getServer()).addFine(p.getUUID(), 64, "ticket", "проверка", null, -1, 0L);
            return DiiaService.payFines(p);
        });
        this.check("штраф: " + r, this.on(p -> Wallet.of(p).kredo == 36 && BankData.get(p.level().getServer()).fines(p.getUUID()) == 0));
        r = this.on(p -> {
            set(p, 0, 0);
            return BankService.cash(p, 5, 1, 3, 5);
        });
        this.check("кредит деньгами: " + r, this.on(p -> Wallet.of(p).kredo) == 300);
        this.on(p -> {
            BankService.sync(p, true, null);
            return null;
        });
        this.ctx.waitTicks(20);
        this.ctx.takeScreenshot("kredo_home");
    }

    /** Долги и штрафы мира до кредо. */
    private void old() {
        CompoundTag tag = new CompoundTag();
        ListTag loans = new ListTag();
        CompoundTag l = new CompoundTag();
        l.putString("owner", "00000000-0000-0000-0000-000000000001");
        l.putInt("currency", 3);
        l.putInt("per", 8);
        l.putInt("dueTotal", 24);
        l.putInt("total", 3);
        loans.add(l);
        tag.put("loans", loans);
        CompoundTag f = new CompoundTag();
        f.putInt("00000000-0000-0000-0000-000000000001", 4);
        tag.put("fines", f);
        BankData d = BankData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
        BankData.Loan a = d.loans.get(0);
        int fine = d.fines(java.util.UUID.fromString("00000000-0000-0000-0000-000000000001"));
        this.check("старый кредит 24 изумруда → " + a.totalDue + " ₭, штраф 4 золота → " + fine + " ₭", a.currency == Wallet.CUR && a.totalDue == 2304 && a.perPayment == 768 && fine == 64);
        CompoundTag again = (CompoundTag)BankData.CODEC.encodeStart(NbtOps.INSTANCE, d).getOrThrow();
        BankData e = BankData.CODEC.parse(NbtOps.INSTANCE, again).getOrThrow();
        this.check("повторная загрузка ничего не умножает", e.loans.get(0).totalDue == 2304);
    }

    private void abroad() {
        for (int i = 0; i < 300 && !this.on(p -> RailService.line() != null); i++) {
            this.ctx.waitTicks(100);
        }

        Vec3 v = this.on(p -> CityLife.point(0.0, 120.0, 40.0));
        this.on(p -> {
            p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            p.teleportTo(p.level(), v.x, v.y, v.z, java.util.Set.of(), 0.0F, 0.0F, true);
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            return null;
        });
        this.ctx.waitTicks(60);
        this.check("игрок в Штайнбурге", this.on(Wallet::abroad));
        double rate = this.on(p -> Country.get(p.level().getServer()).rate);
        int t = this.on(p -> Wallet.foreign(p.level().getServer(), 100));
        this.check("100 ₭ = " + t + " ₮ при курсе " + rate, t == (int)Math.ceil(100 * RailConfig.get().foreignPrice / rate - 1.0E-9));
        String r = this.on(p -> {
            set(p, 0, 500);
            return RailTickets.pay(p, 100, "покупка");
        });
        this.check("платим талерами со счёта: " + r, r == null && this.on(p -> Wallet.of(p).taler == 500 - t && Wallet.of(p).kredo == 0));
        r = this.on(p -> {
            set(p, 1000, 0);
            give(p, ModItems.TALER, 10);
            return RailTickets.pay(p, 100, "покупка");
        });
        int spent = this.on(p -> 1000 - Wallet.of(p).kredo);
        this.check("нехватка талеров — с карты " + spent + " ₭", r == null && spent == (int)Math.ceil((t - 10) * rate * (1.0 + RailConfig.get().cardCommission) - 1.0E-9));
        r = this.on(p -> {
            set(p, 0, 0);
            give(p, Items.EMERALD, 1);
            return Country.pay(p, 3);
        });
        this.check("изумруд и за границей — без меди: " + r, r == null && this.on(p -> copper(p) == 0 && Wallet.of(p).kredo > 60));
        r = this.on(p -> {
            set(p, 0, 0);
            return Country.pay(p, 3);
        });
        this.check("пусто — отказ: " + r, r != null);
        // военная наценка видна в каждой цене города, а доставка считает в талерах
        double city = this.on(p -> com.mavmavcat.domkredit.war.WarEconomy.cityFactor(p.level().getServer()));
        int same = 0;
        for (com.mavmavcat.domkredit.rail.CityService.Menu m : com.mavmavcat.domkredit.rail.CityService.MENU) {
            for (com.mavmavcat.domkredit.rail.CityService.Offer o : m.offers()) {
                same += com.mavmavcat.domkredit.war.WarEconomy.city(o.price(), city * 1.29) <= com.mavmavcat.domkredit.war.WarEconomy.city(o.price(), city) ? 1 : 0;
            }
        }

        this.check("при +29 % подорожало всё, без изменений: " + same, same == 0);
        r = this.on(p -> {
            set(p, 0, 100);
            return FoodService.place(p, "1,1,1", true);
        });
        int bill = FoodService.price(FoodService.menu().get(0), city) + FoodService.price(FoodService.menu().get(1), city) + FoodService.price(FoodService.menu().get(2), city);
        this.check("доставка в Штайнбурге: " + bill + " ₮, " + r, this.on(p -> Wallet.of(p).taler) == 100 - bill);
        this.on(p -> {
            set(p, 700, 90);
            BankService.sync(p, true, null, "FOOD");
            return null;
        });
        this.ctx.waitTicks(20);
        this.ctx.takeScreenshot("kredo_abroad");
        String page = this.ctx.computeOnClient(mc -> mc.screen == null ? "нет экрана" : mc.screen.getClass().getSimpleName());
        this.check("телефон открыт за границей: " + page, page.equals("PhoneScreen"));
        this.on(p -> {
            BankService.sync(p, true, null, "WALLET");
            return null;
        });
        this.ctx.waitTicks(20);
        this.ctx.takeScreenshot("kredo_wallet");
    }
}

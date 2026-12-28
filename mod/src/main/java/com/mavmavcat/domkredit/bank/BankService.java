package com.mavmavcat.domkredit.bank;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.ModItems;
import com.mavmavcat.domkredit.car.CarEntity;
import com.mavmavcat.domkredit.car.CarKeysItem;
import com.mavmavcat.domkredit.car.CarType;
import com.mavmavcat.domkredit.diia.DiiaService;
import com.mavmavcat.domkredit.entity.CollectorEntity;
import com.mavmavcat.domkredit.food.FoodService;
import com.mavmavcat.domkredit.house.Blueprint;
import com.mavmavcat.domkredit.house.BuildManager;
import com.mavmavcat.domkredit.house.HouseType;
import com.mavmavcat.domkredit.item.HouseDeedItem;
import com.mavmavcat.domkredit.law.LawService;
import com.mavmavcat.domkredit.metro.MetroService;
import com.mavmavcat.domkredit.net.SyncPayload;
import com.mavmavcat.domkredit.power.DtekService;
import com.mavmavcat.domkredit.power.PhonePower;
import com.mavmavcat.domkredit.rail.CityLife;
import com.mavmavcat.domkredit.rail.Messenger;
import com.mavmavcat.domkredit.rail.RailBorder;
import com.mavmavcat.domkredit.rail.RailTickets;
import com.mavmavcat.domkredit.road.AccessRoads;
import com.mavmavcat.domkredit.shop.FurnitureService;
import com.mavmavcat.domkredit.taxi.TaxiService;
import com.mavmavcat.domkredit.work.JobService;
import com.mavmavcat.domkredit.work.SaleService;
import com.mavmavcat.domkredit.work.ScrapService;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.entity.EntityTypeTest;

public final class BankService {
    public static final long DAY = 24000L;
    public static final int[] TERMS = new int[]{3, 6, 9, 12};
    public static final int MAX_ACTIVE_LOANS = 4;
    public static final double PACKAGE_DISCOUNT = 0.05;
    /** Сколько кредо стоит слиток: железо, золото, алмаз, изумруд, медь — и само кредо. */
    public static final int[] COPPER_VALUE = new int[]{5, 16, 48, 96, 1, 1};

    private BankService() {
    }

    public static long now(MinecraftServer server) {
        return server.overworld().getDayTime();
    }

    public static long dayIndex(long time) {
        return Math.floorDiv(time, 24000L);
    }

    public static double rate(int months) {
        return months / 3 * 0.1;
    }

    public static int totalWithInterest(int price, int months, double discount) {
        return (int)Math.ceil(price * (1.0 + Math.max(0.0, rate(months) - discount)) - 1.0E-6);
    }

    public static int perPayment(int price, int months, double discount) {
        return (int)Math.ceil((double)totalWithInterest(price, months, discount) / months);
    }

    public static int perPayment(int price, int months) {
        return perPayment(price, months, 0.0);
    }

    public static int convertUp(int amount, int from, int to) {
        if (from == to) {
            return amount;
        }

        long copper = (long)amount * COPPER_VALUE[from];
        return (int)((copper + COPPER_VALUE[to] - 1L) / COPPER_VALUE[to]);
    }

    public static BankService.Plan plan(int currency, int price, int months, double discount) {
        if (months <= 0) {
            return new BankService.Plan(currency, price, price, 1);
        }

        int cur = currency;
        int amount = price;

        while (true) {
            int total = totalWithInterest(amount, months, discount);
            double exact = amount * (1.0 + Math.max(0.0, rate(months) - discount));

            int finer = switch (cur) {
                case 0 -> 4;
                case 1 -> 0;
                case 2, 3 -> 1;
                default -> -1;
            };
            if (finer < 0 || total >= months && total - exact <= amount * 0.1) {
                return new BankService.Plan(cur, amount, total, months);
            }

            amount = convertUp(amount, cur, finer);
            cur = finer;
        }
    }

    public static String money(int amount, int currency) {
        return currency == Wallet.CUR ? Wallet.text(amount) : amount + " " + HouseType.CURRENCY_NAMES[currency];
    }

    public static int count(ServerPlayer p, Item item) {
        int n = 0;

        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.is(item)) {
                n += s.getCount();
            }
        }

        return n;
    }

    public static int take(ServerPlayer p, Item item, int amount) {
        int left = amount;

        for (int i = 0; i < p.getInventory().getContainerSize() && left > 0; i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.is(item)) {
                int t = Math.min(left, s.getCount());
                s.shrink(t);
                left -= t;
            }
        }

        p.getInventory().setChanged();
        return amount - left;
    }

    public static void give(ServerPlayer p, ItemStack stack) {
        if (!p.isAlive()) {
            ItemStack left = p.getEnderChestInventory().addItem(stack);
            if (!left.isEmpty()) {
                ItemEntity ie = new ItemEntity(p.level(), p.getX(), p.getY() + 0.5, p.getZ(), left);
                ie.setThrower(p);
                p.level().addFreshEntity(ie);
            }
        } else {
            if (!p.getInventory().add(stack)) {
                // Не влезло: кладём рядом обычными стопками (стопка больше предела не сохраняется в мире).
                while (!stack.isEmpty()) {
                    p.drop(stack.split(stack.getMaxStackSize()), false);
                }
            }
        }
    }

    public static MutableComponent bank(String text) {
        return Component.literal("[Изумрудный банк] ")
            .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)
            .append(Component.literal(text).withStyle(style -> style.withBold(false).withColor(ChatFormatting.WHITE)));
    }

    public static MutableComponent diia(String text) {
        return Component.literal("[Дія] ")
            .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD)
            .append(Component.literal(text).withStyle(style -> style.withBold(false).withColor(ChatFormatting.WHITE)));
    }

    private static ServerPlayer online(MinecraftServer server, UUID id) {
        return server.getPlayerList().getPlayer(id);
    }

    public static String canTakeLoans(ServerPlayer p, int newLoans) {
        return canBorrow(p, newLoans);
    }

    private static String canBorrow(ServerPlayer p, int newLoans) {
        String wanted = com.mavmavcat.domkredit.law.Breakout.refuse(p);
        if (wanted != null) {
            return wanted;
        }

        MinecraftServer server = p.level().getServer();
        BankData data = BankData.get(server);
        int active = 0;

        for (BankData.Loan l : data.loansOf(p.getUUID())) {
            if (!l.closed) {
                active++;
                if (now(server) > l.nextDue) {
                    return "Отказано: у вас есть просроченный платёж. Сначала погасите долг.";
                }
            }
        }

        int score = Seizure.score(data, p.getUUID());
        if (score < 40) {
            return "Отказано: плохая кредитная история (" + score + "/100). Она восстанавливается сама, пока нет просрочек, — нужно не меньше 40.";
        } else {
            return active + newLoans > 4 ? "Отказано: одновременно можно иметь не больше 4 кредитов (сейчас " + active + ")." : null;
        }
    }

    private static boolean validTerms(int months, int periodDays) {
        boolean termOk = false;

        for (int t : TERMS) {
            termOk |= t == months;
        }

        return termOk && periodDays >= 4 && periodDays <= 7;
    }

    private static BankData.Loan newLoan(ServerPlayer p, String kind, String title, int currency, int price, int months, int periodDays, double discount) {
        MinecraftServer server = p.level().getServer();
        BankData data = BankData.get(server);
        BankData.Loan loan = new BankData.Loan();
        loan.id = data.newId();
        loan.kind = kind;
        loan.title = title;
        loan.owner = p.getUUID();
        loan.ownerName = p.getName().getString();
        BankService.Plan plan = plan(currency, price, months, discount);
        loan.currency = plan.currency();
        loan.totalDue = plan.total();
        loan.perPayment = plan.first();
        loan.paymentsTotal = months;
        loan.periodDays = periodDays;
        loan.nextDue = now(server) + periodDays * 24000L;
        data.loans.add(loan);
        data.setDirty();
        return loan;
    }

    private static void announceLoan(ServerPlayer p, BankData.Loan loan) {
        int low = loan.paymentAt(loan.paymentsTotal - 1);
        String per = low == loan.perPayment ? String.valueOf(low) : low + "–" + loan.perPayment;
        ModChat.send(
            p,
            bank(
                "Кредит «"
                    + loan.title
                    + "» одобрен! Платёж: "
                    + per
                    + " "
                    + Wallet.SIGN
                    + " каждые "
                    + loan.periodDays
                    + " дн., всего платежей: "
                    + loan.paymentsTotal
                    + "."
            )
        );
    }

    public static String loanTitle(BankData data, BankData.Loan loan) {
        if (!loan.title.isEmpty()) {
            return loan.title;
        }

        BankData.OwnedHouse h = data.house(loan.houseId);
        return h == null ? "Кредит" : HouseType.byId(h.type).title;
    }

    public static String buy(ServerPlayer p, HouseType type, boolean furnished, int months, int periodDays, int carIndex) {
        MinecraftServer server = p.level().getServer();
        BankData data = BankData.get(server);
        furnished = type.effectiveFurnished(furnished);
        int price = type.price(furnished);
        CarType car = carIndex >= 0 && months > 0 ? CarType.byIndex(carIndex) : null;
        if (months <= 0) {
            String lack = Wallet.lacks(p, price);
            if (lack != null) {
                return lack;
            }
        } else {
            if (!validTerms(months, periodDays)) {
                return "Неверные условия рассрочки.";
            }

            String refuse = canBorrow(p, car == null ? 1 : 2);
            if (refuse != null) {
                return refuse;
            }
        }

        BankData.OwnedHouse h = new BankData.OwnedHouse();
        h.id = data.newId();
        h.owner = p.getUUID();
        h.type = type.id;
        h.furnished = furnished;
        double discount = car != null ? 0.05 : 0.0;
        if (months <= 0) {
            Wallet.pay(p, price, "дом «" + type.title + "»");
        } else {
            BankData.Loan loan = newLoan(p, "house", type.title, type.currency, price, months, periodDays, discount);
            loan.houseId = h.id;
            h.loanId = loan.id;
            announceLoan(p, loan);
        }

        data.houses.add(h);
        data.setDirty();
        give(p, HouseDeedItem.create(h, type, p.getName().getString()));
        if (car != null) {
            BankData.OwnedCar oc = newCar(p, car);
            BankData.Loan cl = newLoan(p, "car", car.title, car.currency, car.price, months, periodDays, discount);
            cl.carId = oc.id;
            oc.loanId = cl.id;
            announceLoan(p, cl);
            give(p, CarKeysItem.create(oc, car));
        }

        p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8F, 1.2F);
        if (months <= 0) {
            ModChat.send(p, bank("Покупка оформлена! «" + type.title + "» теперь ваш. Документ — в инвентаре."));
            return "Поздравляем с покупкой! Документ у вас в инвентаре.";
        } else {
            return car != null ? "Пакет «дом + авто» оформлен со скидкой! Документ и ключи в инвентаре." : "Кредит одобрен! Документ у вас в инвентаре.";
        }
    }

    private static BankData.OwnedCar newCar(ServerPlayer p, CarType type) {
        BankData data = BankData.get(p.level().getServer());
        BankData.OwnedCar c = new BankData.OwnedCar();
        c.id = data.newId();
        c.owner = p.getUUID();
        c.type = type.id;
        data.cars.add(c);
        data.setDirty();
        return c;
    }

    public static String buyCar(ServerPlayer p, CarType type, int months, int periodDays) {
        if (months <= 0) {
            String lack = Wallet.pay(p, type.price, "авто «" + type.title + "»");
            if (lack != null) {
                return lack;
            }

            BankData.OwnedCar c = newCar(p, type);
            give(p, CarKeysItem.create(c, type));
        } else {
            if (!validTerms(months, periodDays)) {
                return "Неверные условия рассрочки.";
            }

            String refuse = canBorrow(p, 1);
            if (refuse != null) {
                return refuse;
            }

            BankData.OwnedCar c = newCar(p, type);
            BankData.Loan loan = newLoan(p, "car", type.title, type.currency, type.price, months, periodDays, 0.0);
            loan.carId = c.id;
            c.loanId = loan.id;
            announceLoan(p, loan);
            give(p, CarKeysItem.create(c, type));
        }

        p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8F, 1.4F);
        return "«" + type.title + "» ваша! Ключи в инвентаре — ПКМ ими по земле.";
    }

    public static String towCar(ServerPlayer p, int carId) {
        BankData data = BankData.get(p.level().getServer());
        BankData.OwnedCar c = data.car(carId);
        if (c != null && c.owner.equals(p.getUUID())) {
            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                if (CarKeysItem.carId(p.getInventory().getItem(i)) == carId) {
                    return "Ключи от этой машины уже у вас в инвентаре.";
                }
            }

            c.token++;
            c.parked = false;
            data.setDirty();
            removeCar(p.level().getServer(), carId);
            give(p, CarKeysItem.create(c, CarType.byId(c.type)));
            return "Эвакуатор забрал машину в гараж. Ключи — в инвентаре.";
        } else {
            return "Машина не найдена.";
        }
    }

    private static void removeCar(MinecraftServer server, int carId) {
        for (ServerLevel level : server.getAllLevels()) {
            for (CarEntity e : level.getEntities(EntityTypeTest.forClass(CarEntity.class), ex -> ex.carId() == carId)) {
                e.ejectPassengers();
                e.discard();
            }
        }
    }

    /** Машину забирают, где бы она ни была: и стоящую, и ту, что лежит ключами в инвентаре хозяина. */
    public static void recallCar(ServerPlayer p, BankData.OwnedCar c) {
        removeCar(p.level().getServer(), c.id);
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (CarKeysItem.carId(p.getInventory().getItem(i)) == c.id) {
                p.getInventory().setItem(i, ItemStack.EMPTY);
            }
        }
    }

    public static String cash(ServerPlayer p, int currency, int amountIdx, int months, int periodDays) {
        if (validTerms(months, periodDays)) {
            String refuse = canBorrow(p, 1);
            if (refuse != null) {
                return refuse;
            }

            int[] amounts = ShopCatalog.CASH_AMOUNTS;
            int amount = amounts[Math.max(0, Math.min(amounts.length - 1, amountIdx))];
            BankData.Loan loan = newLoan(p, "cash", "Деньги на карту: " + amount + " " + Wallet.SIGN, Wallet.CUR, amount, months, periodDays, 0.0);
            Wallet.earn(p, amount, "кредит деньгами");
            announceLoan(p, loan);
            p.level().playSound(null, p.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0F, 0.8F);
            return "На карту зачислено " + amount + " " + Wallet.SIGN + ". Вернуть: " + money(loan.payoffAmount(), loan.currency) + " за " + months + " платежей.";
        } else {
            return "Неверные условия кредита.";
        }
    }

    public static String goods(ServerPlayer p, int index, int months, int periodDays) {
        ShopCatalog.Good g = ShopCatalog.good(index);
        if (months <= 0) {
            String lack = Wallet.pay(p, g.price(), "магазин: " + g.title());
            if (lack != null) {
                return lack;
            }
        } else {
            if (!validTerms(months, periodDays)) {
                return "Неверные условия кредита.";
            }

            String refuse = canBorrow(p, 1);
            if (refuse != null) {
                return refuse;
            }
        }

        List<ItemStack> items = g.items().apply(p.level().getServer());
        if (months > 0) {
            BankData.Loan loan = newLoan(p, "goods", g.title(), g.currency(), g.price(), months, periodDays, 0.0);
            loan.things = Seizure.encode(items, 1);
            announceLoan(p, loan);
        }

        for (ItemStack s : items) {
            give(p, s);
        }

        p.level().playSound(null, p.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 1.0F, 1.0F);
        return "«" + g.title() + "» — в инвентаре!";
    }

    public static String charge(ServerPlayer p, String kind, String title, int currency, int price, int months, int periodDays) {
        return charge(p, kind, title, currency, price, months, periodDays, "");
    }

    public static String charge(ServerPlayer p, String kind, String title, int currency, int price, int months, int periodDays, String things) {
        if (months <= 0) {
            return Wallet.pay(p, price * COPPER_VALUE[currency], title);
        } else {
            if (!validTerms(months, periodDays)) {
                return "Неверные условия рассрочки.";
            }

            String refuse = canBorrow(p, 1);
            if (refuse != null) {
                return refuse;
            }

            BankData.Loan loan = newLoan(p, kind, title, currency, price, months, periodDays, 0.0);
            loan.things = things;
            announceLoan(p, loan);
            return null;
        }
    }

    public static String pay(ServerPlayer p, int loanId, boolean full) {
        MinecraftServer server = p.level().getServer();
        BankData data = BankData.get(server);
        BankData.Loan loan = data.loan(loanId);
        if (loan == null || !loan.owner.equals(p.getUUID())) {
            return "Кредит не найден.";
        }

        if (loan.closed) {
            return "Этот кредит уже погашен.";
        }

        int amount = full ? loan.payoffAmount() : loan.amountDueNow();
        String lack = Wallet.pay(p, amount, "кредит «" + loanTitle(data, loan) + "»");
        if (lack != null) {
            return lack;
        }

        boolean onTime = now(server) <= loan.nextDue;
        if (full) {
            loan.paymentsMade = loan.paymentsTotal;
        } else {
            loan.paymentsMade++;
            loan.nextDue = loan.nextDue + loan.periodDays * 24000L;
        }

        loan.penalty = 0;
        loan.penaltyDays = 0;
        loan.partialPaid = 0;
        loan.reminded = false;
        loan.warnedAt = Long.MIN_VALUE;
        loan.seized = false;
        String msg;
        if (loan.paymentsMade >= loan.paymentsTotal) {
            loan.closed = true;
            msg = "Кредит «" + loanTitle(data, loan) + "» полностью погашен! Спасибо, что выбрали Изумрудный банк!";
            p.level().playSound(null, p.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.0F);
        } else {
            msg = "Платёж принят: " + money(amount, loan.currency) + ". Осталось платежей: " + loan.remainingPayments() + ".";
            p.level().playSound(null, p.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0F, 1.0F);
        }

        data.setDirty();
        ModChat.send(p, bank(msg));
        if (loan.closed) {
            Seizure.change(server, data, p.getUUID(), onTime ? 7 : 3, "кредит погашен");
        } else if (onTime) {
            Seizure.change(server, data, p.getUUID(), 2, "платёж вовремя");
        }

        if (loan.closed || now(server) <= loan.nextDue) {
            CollectorEntity.dismiss(p, loan.id, true);
        }

        return msg;
    }

    public static String reissueDeed(ServerPlayer p, int houseId) {
        BankData data = BankData.get(p.level().getServer());
        BankData.OwnedHouse h = data.house(houseId);
        if (h != null && h.owner.equals(p.getUUID())) {
            if (h.placed) {
                return "Дом уже построен.";
            }

            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                if (HouseDeedItem.houseId(p.getInventory().getItem(i)) == houseId) {
                    return "Документ на этот дом уже у вас в инвентаре.";
                }
            }

            give(p, HouseDeedItem.create(h, HouseType.byId(h.type), p.getName().getString()));
            return "Выдан дубликат документа.";
        } else {
            return "Дом не найден.";
        }
    }

    public static String requestRepair(ServerPlayer p, int houseId) {
        MinecraftServer server = p.level().getServer();
        BankData data = BankData.get(server);
        BankData.SelfBuilt sb = data.selfBuilt(houseId);
        if (sb != null && sb.owner.equals(p.getUUID())) {
            return DiiaService.requestRepair(p, sb);
        }

        BankData.OwnedHouse h = data.house(houseId);
        if (h == null || !h.owner.equals(p.getUUID())) {
            return "Будинок не знайдено.";
        }

        if (data.fines(p.getUUID()) > 0) {
            return "Відмовлено: спочатку сплатіть штрафи (" + money(data.fines(p.getUUID()), Wallet.CUR) + ").";
        }

        if (!h.placed || h.building || BuildManager.isBuilding(h.id)) {
            return "Будинок ще не збудовано.";
        }

        if (h.repairState == 1) {
            return "Заяву №" + h.repairNumber + " вже розглядають.";
        }

        BankData.Loan loan = h.loanId >= 0 ? data.loan(h.loanId) : null;
        if (loan != null && !loan.closed && now(server) > loan.nextDue) {
            return "Відмовлено: за будинком є прострочена заборгованість перед банком.";
        }

        int dmg = BuildManager.damage(BuildManager.levelOf(server, h), h);
        if (dmg < 0) {
            return "Немає зв'язку з об'єктом. Підійдіть ближче до будинку.";
        }

        if (dmg == 0) {
            return "Пошкоджень не виявлено. Будинок цілий!";
        }

        if (com.mavmavcat.domkredit.war.WarService.scarred(server, h)) {
            return "Це наслідки обстрілу — міська бригада вже відновлює будинок безкоштовно. Заява не потрібна.";
        }

        RandomSource r = p.getRandom();
        h.repairState = 1;
        h.repairNumber = 100000 + r.nextInt(900000);
        int days = 3 + r.nextInt(3);
        h.repairDue = now(server) + days * 24000L;
        h.lastDamage = dmg;
        data.setDirty();
        p.level().playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 1.0F, 1.4F);
        ModChat.send(p, diia("Заяву №" + h.repairNumber + " прийнято. Пошкоджено блоків: " + dmg + ". Строк відновлення: " + days + " дн."));
        return "Заяву прийнято! Будинок відновлять протягом " + days + " днів.";
    }

    public static boolean insideOwnHouse(ServerPlayer p) {
        BankData data = BankData.get(p.level().getServer());
        String dim = p.level().dimension().identifier().toString();
        BlockPos pos = p.blockPosition();

        for (BankData.OwnedHouse h : data.housesOf(p.getUUID())) {
            if (h.placed && h.dimension.equals(dim)) {
                Blueprint b = HouseType.byId(h.type).blueprint(h.furnished);
                BlockPos a = BuildManager.toWorld(h.origin, h.rotation, b, 0, 0, 0);
                BlockPos c = BuildManager.toWorld(h.origin, h.rotation, b, b.width - 1, b.height, b.depth - 1);
                if (pos.getX() >= Math.min(a.getX(), c.getX())
                    && pos.getX() <= Math.max(a.getX(), c.getX())
                    && pos.getZ() >= Math.min(a.getZ(), c.getZ())
                    && pos.getZ() <= Math.max(a.getZ(), c.getZ())
                    && pos.getY() >= h.origin.getY()
                    && pos.getY() <= h.origin.getY() + b.height
                    && !p.level().canSeeSky(pos)) {
                    return true;
                }
            }
        }

        return false;
    }

    public static BlockPos entranceNear(ServerPlayer p, int radius) {
        BankData data = BankData.get(p.level().getServer());
        String dim = p.level().dimension().identifier().toString();
        BlockPos best = null;
        double bestD = radius * radius;

        for (BankData.OwnedHouse h : data.housesOf(p.getUUID())) {
            if (h.placed && h.dimension.equals(dim)) {
                Blueprint b = HouseType.byId(h.type).blueprint(h.furnished);
                BlockPos center = BuildManager.toWorld(h.origin, h.rotation, b, b.width / 2, 0, b.depth / 2);
                double d = center.distSqr(p.blockPosition());
                if (d < bestD) {
                    bestD = d;
                    best = BuildManager.toWorld(h.origin, h.rotation, b, b.width / 2, 1, -1);
                }
            }
        }

        return best;
    }

    public static void tick(MinecraftServer server) {
        if (server.getTickCount() % 20 == 0) {
            BankData data = BankData.get(server);
            long t = now(server);
            long today = dayIndex(t);

            for (BankData.Loan loan : data.loans) {
                if (!loan.closed) {
                    ServerPlayer p = online(server, loan.owner);
                    String title = loanTitle(data, loan);
                    if (t > loan.nextDue) {
                        int overdueDays = (int)((t - loan.nextDue) / 24000L) + 1;

                        while (loan.penaltyDays < overdueDays) {
                            loan.penalty = loan.penalty + Math.max(1, Math.round(loan.perPayment * 0.1F));
                            loan.penaltyDays++;
                            Seizure.change(server, data, loan.owner, -3, null);
                            data.setDirty();
                            if (p != null) {
                                ModChat.send(
                                    p,
                                    bank(
                                            "Просрочка по кредиту «"
                                                + title
                                                + "»: "
                                                + loan.penaltyDays
                                                + " дн. Начислена пеня, кредитная история портится. К оплате: "
                                                + money(loan.amountDueNow(), loan.currency)
                                                + "."
                                        )
                                        .withStyle(ChatFormatting.RED)
                                );
                            }
                        }

                        // за границу коллектор не ездит: пеня капает, а визит и изъятие — когда должник вернётся
                        boolean canVisit = p != null && !p.isSpectator() && p.isAlive() && !com.mavmavcat.domkredit.rail.Country.away(p) && !com.mavmavcat.domkredit.law.LawService.jailed(p);
                        long seizeAt = Seizure.seizeAt(loan);
                        if (seizeAt != Long.MAX_VALUE && canVisit) {
                            if (loan.warnedAt == Long.MIN_VALUE && t >= seizeAt - 24000L) {
                                loan.warnedAt = t;
                                loan.lastCollectorDay = today;
                                data.setDirty();
                                CollectorEntity.dispatch(p, loan, Math.min(3, overdueDays), Seizure.warn(data, loan, p), false);
                                continue;
                            }

                            if (loan.warnedAt != Long.MIN_VALUE && t >= seizeAt && (!loan.seized || loan.lastCollectorDay < today)) {
                                loan.lastCollectorDay = today;
                                String note = Seizure.seize(server, data, loan, p);
                                CollectorEntity.dispatch(p, loan, 3, note, true);
                                continue;
                            }
                        }

                        if (canVisit && loan.lastCollectorDay < today) {
                            loan.lastCollectorDay = today;
                            data.setDirty();
                            CollectorEntity.dispatch(p, loan, Math.min(3, overdueDays), null, false);
                        }
                    } else if (!loan.reminded && loan.nextDue - t <= 24000L && p != null) {
                        loan.reminded = true;
                        data.setDirty();
                        ModChat.send(
                            p,
                            bank(
                                "Напоминание: меньше чем через день платёж по кредиту «"
                                    + title
                                    + "» — "
                                    + money(loan.amountDueNow(), loan.currency)
                                    + ". Оплатить можно в телефоне."
                            )
                        );
                        p.level().playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 1.0F, 1.0F);
                    }
                }
            }

            Seizure.dailyRecovery(server, data, today, t);

            for (BankData.OwnedHouse h : data.houses) {
                if (h.repairState == 1 && t >= h.repairDue && h.placed && !BuildManager.isBuilding(h.id)) {
                    ServerLevel level = BuildManager.levelOf(server, h);
                    h.repairState = 2;
                    data.setDirty();
                    int number = h.repairNumber;
                    UUID owner = h.owner;
                    BuildManager.start(
                        level,
                        h,
                        false,
                        restored -> {
                            ServerPlayer op = online(server, owner);
                            if (op != null) {
                                ModChat.send(
                                    op, diia("Заяву №" + number + " виконано! Будинок відновлено (" + restored + " блоків). Дякуємо, що користуєтесь Дією!")
                                );
                                op.level().playSound(null, op.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.2F);
                            }
                        }
                    );
                    ServerPlayer p = online(server, owner);
                    if (p != null) {
                        ModChat.send(p, diia("Бригада Дії.Відновлення прибула на об'єкт за заявою №" + number + "."));
                    }
                }
            }
        }
    }

    public static void resumeBuilds(MinecraftServer server) {
        BuildManager.reset();
        TaxiService.reset();
        DiiaService.reset();
        BankData data = BankData.get(server);

        for (BankData.OwnedHouse h : data.houses) {
            if (h.building) {
                startBuild(server, h);
            }
        }
    }

    public static void startBuild(MinecraftServer server, BankData.OwnedHouse h) {
        BankData data = BankData.get(server);
        h.building = true;
        data.setDirty();
        UUID owner = h.owner;
        String title = HouseType.byId(h.type).title;
        BuildManager.start(BuildManager.levelOf(server, h), h, true, n -> {
            h.building = false;
            BuildManager.remember(h);
            data.setDirty();
            ServerPlayer op = online(server, owner);
            if (op != null) {
                ModChat.send(op, bank("Строительство завершено! Добро пожаловать: «" + title + "»."));
                op.level().playSound(null, op.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.0F);
            }
        });
    }

    public static void assault(MinecraftServer server, int loanId, ServerPlayer p) {
        BankData data = BankData.get(server);
        BankData.Loan loan = data.loan(loanId);
        if (loan != null && !loan.closed) {
            int fine = Math.max(1, Math.round(loan.perPayment * 0.2F));
            loan.penalty += fine;
            Seizure.change(server, data, p.getUUID(), -5, "нападение на сотрудника банка");
            data.setDirty();
            ModChat.send(p, bank("Нападение на сотрудника банка! Штраф " + money(fine, loan.currency) + " добавлен к долгу.").withStyle(ChatFormatting.RED));
        }
    }

    public static int confiscate(ServerPlayer p, int loanId) {
        BankData data = BankData.get(p.level().getServer());
        BankData.Loan loan = data.loan(loanId);
        if (loan != null && !loan.closed) {
            int due = loan.amountDueNow();
            if (Wallet.lacks(p, due) == null) {
                pay(p, loanId, false);
                return due;
            }

            int taken = Wallet.seize(p, due, "взыскание по кредиту");
            loan.partialPaid += taken;
            data.setDirty();
            if (taken > 0) {
                ModChat.send(
                    p,
                    bank("Коллекторы изъяли " + money(taken, loan.currency) + " в счёт долга. Осталось: " + money(loan.amountDueNow(), loan.currency) + ".")
                        .withStyle(ChatFormatting.RED)
                );
            }

            return taken;
        } else {
            return 0;
        }
    }

    public static void sync(ServerPlayer p, boolean open, String toast) {
        ServerPlayNetworking.send(p, new SyncPayload(syncJson(p, toast).toString(), open && canOpen(p)));
    }

    public static void sync(ServerPlayer p, boolean open, String toast, String page) {
        JsonObject o = syncJson(p, toast);
        o.addProperty("page", page);
        ServerPlayNetworking.send(p, new SyncPayload(o.toString(), open && canOpen(p)));
    }

    private static boolean canOpen(ServerPlayer p) {
        if (PhonePower.dead(p)) {
            p.displayClientMessage(Component.literal("Телефон разрядился — зарядите его в розетке или от повербанка.").withStyle(ChatFormatting.RED), true);
            return false;
        } else {
            return true;
        }
    }

    public static JsonObject syncJson(ServerPlayer p, String toast) {
        Wallet.as(p);
        MinecraftServer server = p.level().getServer();
        BankData data = BankData.get(server);
        long t = now(server);
        JsonObject o = new JsonObject();
        o.addProperty("day", dayIndex(t) + 1L);
        o.addProperty("time", Math.floorMod(t, 24000L));
        if (toast != null) {
            o.addProperty("toast", toast);
        }

        JsonArray have = new JsonArray();

        for (int c = 0; c < 5; c++) {
            have.add(count(p, HouseType.currencyItem(c)));
        }

        have.add(count(p, Items.PAPER));
        o.add("have", have);
        o.add("money", Wallet.json(p));
        o.add("furn", FurnitureService.json(p));
        o.add("util", UtilityService.json(p));
        o.add("law", LawService.json(p));
        o.add("pres", com.mavmavcat.domkredit.law.President.json(p));
        o.add("war", com.mavmavcat.domkredit.war.WarService.json(p));
        o.add("taxi", TaxiService.json(p));
        o.add("dtek", DtekService.json(server));
        o.add("homes", AccessRoads.json(p));
        o.add("cityHomes", CityLife.homesJson(p));
        o.add("eld", com.mavmavcat.domkredit.rail.Eldaria.json(p));
        o.add("metro", MetroService.json(p));
        o.add("rail", RailTickets.json(p));
        JsonArray loans = new JsonArray();
        List<BankData.Loan> mine = data.loansOf(p.getUUID());

        int paid = 0;
        for (int i = mine.size() - 1; i >= 0; i--) {
            BankData.Loan l = mine.get(i);
            // из погашенных телефон показывает последние двадцать: за долгую игру их копятся сотни
            if (l.closed && ++paid > 20) {
                continue;
            }

            JsonObject j = new JsonObject();
            j.addProperty("id", l.id);
            j.addProperty("house", loanTitle(data, l));
            j.addProperty("kind", l.kind);
            j.addProperty("cur", l.currency);
            j.addProperty("per", l.perPayment);
            j.addProperty("due", l.amountDueNow());
            j.addProperty("payoff", l.payoffAmount());
            j.addProperty("made", l.paymentsMade);
            j.addProperty("total", l.paymentsTotal);
            j.addProperty("period", l.periodDays);
            j.addProperty("penalty", l.penalty);
            j.addProperty("partial", l.partialPaid);
            j.addProperty("left", l.nextDue - t);
            j.addProperty("closed", l.closed);
            j.addProperty("seizeIn", Seizure.seizeIn(l, t));
            j.addProperty("seizeWhat", Seizure.what(data, l));
            loans.add(j);
        }

        o.add("loans", loans);
        o.addProperty("credit", Seizure.score(data, p.getUUID()));
        JsonArray houses = new JsonArray();

        for (BankData.OwnedHouse h : data.housesOf(p.getUUID())) {
            HouseType type = HouseType.byId(h.type);
            Blueprint b = type.blueprint(h.furnished);
            JsonObject j = new JsonObject();
            j.addProperty("id", h.id);
            j.addProperty("type", type.ordinal());
            j.addProperty("furnished", h.furnished);
            j.addProperty("placed", h.placed);
            j.addProperty("building", h.building || BuildManager.isBuilding(h.id));
            j.addProperty("x", h.origin.getX());
            j.addProperty("y", h.origin.getY());
            j.addProperty("z", h.origin.getZ());
            j.addProperty("dim", h.dimension);
            j.addProperty("loan", h.loanId);
            j.addProperty("repair", h.repairState);
            j.addProperty("repairLeft", h.repairDue - t);
            j.addProperty("repairNo", h.repairNumber);
            int dmg = h.placed && !h.building ? BuildManager.damage(BuildManager.levelOf(server, h), h) : 0;
            j.addProperty("damage", dmg);
            j.addProperty("blocks", b.size());
            houses.add(j);
        }

        o.add("houses", houses);
        JsonArray cars = new JsonArray();

        for (BankData.OwnedCar c : data.cars) {
            if (c.owner.equals(p.getUUID())) {
                JsonObject j = new JsonObject();
                j.addProperty("id", c.id);
                j.addProperty("type", CarType.byId(c.type).ordinal());
                j.addProperty("parked", c.parked);
                j.addProperty("x", c.lastPos.getX());
                j.addProperty("y", c.lastPos.getY());
                j.addProperty("z", c.lastPos.getZ());
                j.addProperty("loan", c.loanId);
                cars.add(j);
            }
        }

        o.add("cars", cars);
        o.add("food", FoodService.json(p));
        o.add("diia", DiiaService.json(p));
        o.add("msg", Messenger.json(p));
        o.add("border", RailBorder.json(p));
        o.add("jobs", JobService.json(p));
        o.add("scrap", ScrapService.json(p));
        o.add("sales", SaleService.json(p));
        return o;
    }

    public static void onJoin(ServerPlayer p) {
        BankData data = BankData.get(p.level().getServer());
        String id = p.getUUID().toString();
        if (!data.gifted.contains(id)) {
            data.gifted.add(id);
            data.setDirty();
            give(p, new ItemStack(ModItems.PHONE));
            ModChat.send(p, bank("Добро пожаловать! Дарим вам смартфон — в нём дома, машины, работа, доставка, банк и Дія."));
        }
    }

    public record Plan(int currency, int price, int total, int months) {
        public int first() {
            return (this.total + this.months - 1) / this.months;
        }

        public int last() {
            return this.total / this.months;
        }

        public String perText() {
            return this.first() == this.last() ? String.valueOf(this.first()) : this.last() + "–" + this.first();
        }
    }
}

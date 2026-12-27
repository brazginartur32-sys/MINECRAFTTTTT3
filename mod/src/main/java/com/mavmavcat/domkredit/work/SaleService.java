package com.mavmavcat.domkredit.work;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.diia.DiiaService;
import com.mavmavcat.domkredit.entity.AppraiserEntity;
import com.mavmavcat.domkredit.entity.CollectorEntity;
import com.mavmavcat.domkredit.entity.ModNpc;
import com.mavmavcat.domkredit.house.Blueprint;
import com.mavmavcat.domkredit.house.BuildManager;
import com.mavmavcat.domkredit.house.HouseType;
import com.mavmavcat.domkredit.law.LawService;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

public final class SaleService {
    public static final double BANK_SHARE = 0.65;
    private static final long APPRAISAL_DAYS = 5L;
    private static final long APPRAISER_TIMEOUT = 6000L;
    public static final String[] BUYERS = new String[]{
        "Семья Коваленко",
        "Пан Грицько",
        "Молодожёны Бондаренко",
        "Бизнесмен Аркадий",
        "Пенсионерка Валентина",
        "Программист Тарас",
        "Фермер Степан",
        "Художница Мирослава"
    };

    private SaleService() {
    }

    private static MutableComponent tag(String text) {
        return Component.literal("[АН «Ключ»] ")
            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
            .append(Component.literal(text).withStyle(s -> s.withBold(false).withColor(ChatFormatting.WHITE)));
    }

    private static long now(MinecraftServer server) {
        return BankService.now(server);
    }

    private static SaleService.Home home(BankData data, ServerPlayer p, int id) {
        BankData.OwnedHouse h = data.house(id);
        if (h != null && h.owner.equals(p.getUUID())) {
            HouseType t = HouseType.byId(h.type);
            Blueprint b = t.blueprint(h.furnished);
            return new SaleService.Home(
                id,
                false,
                t.title,
                h.dimension,
                BuildManager.toWorld(h.origin, h.rotation, b, b.width / 2, 1, -1),
                BuildManager.toWorld(h.origin, h.rotation, b, b.width / 2, 1, b.depth / 2),
                t.currency,
                h,
                null
            );
        } else {
            BankData.SelfBuilt s = data.selfBuilt(id);
            return s != null && s.owner.equals(p.getUUID())
                ? new SaleService.Home(id, true, "Свой дом №" + s.number, s.dimension, s.inside, s.inside, com.mavmavcat.domkredit.bank.Wallet.CUR, null, s)
                : null;
        }
    }

    private static String sellable(MinecraftServer server, SaleService.Home home) {
        if (home.bank != null) {
            BankData.OwnedHouse h = home.bank;
            if (!h.placed) {
                return "Сначала постройте дом — продаём только построенные.";
            }

            if (h.building || BuildManager.isBuilding(h.id)) {
                return "Дом ещё строится.";
            }

            if (h.repairState == 1) {
                return "Дом на восстановлении в Дії — дождитесь окончания.";
            }

            if (com.mavmavcat.domkredit.war.WarService.scarred(server, h)) {
                return "Дом чинят после обстрела — дождитесь, пока бригада закончит.";
            }
        } else {
            BankData.SelfBuilt s = home.own;
            if (s.state != 9) {
                return "Продать можно только зарегистрированный в Дії дом (есть свидетельство).";
            }

            if (s.repairState == 1 || BuildManager.isBuilding(s.id)) {
                return "Дом на восстановлении в Дії — дождитесь окончания.";
            }

            if (com.mavmavcat.domkredit.war.WarService.scarred(server.overworld(), s.min.getX(), s.min.getZ(), s.max.getX(), s.max.getZ())) {
                return "Дом чинят после обстрела — дождитесь, пока бригада закончит.";
            }
        }

        return null;
    }

    private static int debt(BankData data, SaleService.Home home) {
        if (home.bank != null && home.bank.loanId >= 0) {
            BankData.Loan l = data.loan(home.bank.loanId);
            return l != null && !l.closed ? BankService.convertUp(l.payoffAmount(), l.currency, home.currency) : 0;
        } else {
            return 0;
        }
    }

    private static int[] condition(MinecraftServer server, SaleService.Home home) {
        if (home.bank != null) {
            ServerLevel level = BuildManager.levelOf(server, home.bank);
            return new int[]{BuildManager.damage(level, home.bank), BuildManager.blueprintOf(level, home.bank).size()};
        } else {
            int blocks = home.own.snapshot == null ? 1 : Math.max(1, home.own.snapshot.getIntArray("data").map(a -> a.length / 2).orElse(1));
            return new int[]{DiiaService.damage(server, home.own), blocks};
        }
    }

    private static int basePrice(SaleService.Home home) {
        if (home.bank != null) {
            return HouseType.byId(home.bank.type).price(home.bank.furnished);
        }

        BankData.SelfBuilt s = home.own;
        return com.mavmavcat.domkredit.bank.Wallet.FINE * Math.min(160, 6 + s.area / 2 + s.volume / 30);
    }

    public static String callAppraiser(ServerPlayer p, int id) {
        MinecraftServer server = p.level().getServer();
        BankData data = BankData.get(server);
        SaleService.Home home = home(data, p, id);
        if (home == null) {
            return "Дом не найден.";
        }

        String why = sellable(server, home);
        if (why != null) {
            return why;
        }

        BankData.Sale sale = data.sale(id);
        if (sale != null && sale.state >= 2) {
            return "Дом уже оценён: " + BankService.money(sale.value, sale.currency) + ".";
        }

        if (sale != null && sale.state == 1 && now(server) < sale.due) {
            return "Оценщик уже в пути.";
        }

        if (p.level().dimension().identifier().toString().equals(home.dim) && p.blockPosition().closerThan(home.center, 40.0)) {
            AppraiserEntity e = ModNpc.spawn(ModEntities.APPRAISER, p, home.door);
            if (e == null) {
                return "Оценщик не смог приехать. Попробуйте ещё раз.";
            }

            e.setup(id, AppraiserEntity.NAMES[p.getRandom().nextInt(AppraiserEntity.NAMES.length)]);
            if (sale == null) {
                sale = new BankData.Sale();
                sale.owner = p.getUUID();
                sale.houseId = id;
                sale.self = home.self;
                data.sales.add(sale);
            }

            sale.state = 1;
            sale.due = now(server) + 6000L;
            data.setDirty();
            p.level().playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 1.0F, 1.2F);
            return "Оценщик едет к дому! Встретьте его.";
        } else {
            return "Оценщик осматривает дом при хозяине — подойдите к дому ближе (40 блоков).";
        }
    }

    public static String finishAppraisal(ServerPlayer p, int id) {
        MinecraftServer server = p.level().getServer();
        BankData data = BankData.get(server);
        SaleService.Home home = home(data, p, id);
        BankData.Sale sale = data.sale(id);
        if (home != null && sale != null) {
            int[] c = condition(server, home);
            int dmg = Math.max(0, c[0]);
            double cond = Math.max(0.3, 1.0 - 2.0 * dmg / Math.max(1, c[1]));
            double war = com.mavmavcat.domkredit.war.WarEconomy.homes(server);
            double market = (0.85 + p.getRandom().nextDouble() * 0.3) * war;
            sale.value = Math.max(1, (int)Math.round(basePrice(home) * 0.85 * cond * market));
            sale.currency = home.currency;
            sale.damage = dmg;
            sale.state = 2;
            sale.until = now(server) + 120000L;
            data.setDirty();
            String money = BankService.money(sale.value, sale.currency);
            ModChat.send(p, tag("Оценка «" + home.title + "» сохранена в приложении «Продажа» и действует 5 дней."));
            p.level().playSound(null, p.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 1.0F);
            String mood = war < 0.93 ? "Во время войны дома стоят дешевле: после мира дали бы больше." : market > 1.05 ? "Рынок сейчас на подъёме — вам повезло!" : (market < 0.95 ? "Рынок сейчас просел, увы." : "Рынок спокойный.");
            return (dmg > 0 ? "Есть повреждения — это снижает цену. " : "Дом в отличном состоянии. ") + mood + " Моя оценка: " + money + ".";
        } else {
            return "Хм, а дом-то уже не ваш. До свидания!";
        }
    }

    public static String list(ServerPlayer p, int id) {
        MinecraftServer server = p.level().getServer();
        BankData data = BankData.get(server);
        SaleService.Home home = home(data, p, id);
        BankData.Sale sale = data.sale(id);
        if (home != null && sale != null && sale.state == 2) {
            String why = sellable(server, home);
            if (why != null) {
                return why;
            }

            if (debt(data, home) > sale.value) {
                return "Долг по кредиту (" + BankService.money(debt(data, home), sale.currency) + ") больше цены дома. Сначала погасите часть.";
            }

            sale.state = 3;
            sale.due = now(server) + 12000L + p.getRandom().nextInt(48000);
            data.setDirty();
            return "Объявление опубликовано! Покупатель найдётся в течение 1–2 дней.";
        } else {
            return "Сначала нужна оценка дома.";
        }
    }

    public static String unlist(ServerPlayer p, int id) {
        MinecraftServer server = p.level().getServer();
        BankData data = BankData.get(server);
        BankData.Sale sale = data.sale(id);
        if (sale != null && sale.owner.equals(p.getUUID()) && sale.state >= 3) {
            sale.state = 2;
            sale.until = Math.max(sale.until, now(server) + 24000L);
            data.setDirty();
            return "Объявление снято.";
        } else {
            return "Дом не выставлен на продажу.";
        }
    }

    public static String decline(ServerPlayer p, int id) {
        MinecraftServer server = p.level().getServer();
        BankData data = BankData.get(server);
        BankData.Sale sale = data.sale(id);
        if (sale != null && sale.owner.equals(p.getUUID()) && sale.state == 4) {
            sale.state = 3;
            sale.due = now(server) + 12000L + p.getRandom().nextInt(24000);
            data.setDirty();
            return "Вы отказали покупателю. Ищем следующего.";
        } else {
            return "Предложения нет.";
        }
    }

    public static String accept(ServerPlayer p, int id) {
        BankData data = BankData.get(p.level().getServer());
        BankData.Sale sale = data.sale(id);
        return sale != null && sale.owner.equals(p.getUUID()) && sale.state == 4 ? complete(p, sale, sale.offer, sale.buyer) : "Предложения нет.";
    }

    public static String sellToBank(ServerPlayer p, int id) {
        BankData data = BankData.get(p.level().getServer());
        BankData.Sale sale = data.sale(id);
        return sale != null && sale.owner.equals(p.getUUID()) && sale.state >= 2
            ? complete(p, sale, Math.max(1, (int)Math.floor(sale.value * 0.65)), "Изумрудный банк")
            : "Сначала нужна оценка дома.";
    }

    private static String complete(ServerPlayer p, BankData.Sale sale, int price, String buyer) {
        MinecraftServer server = p.level().getServer();
        BankData data = BankData.get(server);
        SaleService.Home home = home(data, p, sale.houseId);
        if (home == null) {
            data.sales.remove(sale);
            data.setDirty();
            return "Дом не найден.";
        }

        String why = sellable(server, home);
        if (why != null) {
            return why;
        }

        int dmg = condition(server, home)[0];
        if (dmg > sale.damage + 8) {
            data.sales.remove(sale);
            data.setDirty();
            return "Сделка сорвалась: после оценки дом повредили (" + dmg + " бл.). Восстановите его и вызовите оценщика заново.";
        }

        int debt = debt(data, home);
        if (debt > price) {
            return "Долг по кредиту (" + BankService.money(debt, sale.currency) + ") больше суммы сделки.";
        }

        // долг за коммуналку с продажей не сгорает: его удерживают из суммы сделки (сколько хватит)
        int owed = home.bank != null ? home.bank.utilOwed : home.own.utilOwed;
        int utilities = owed > 0 ? Math.min(price - debt, BankService.convertUp(owed, 4, sale.currency)) : 0;

        if (debt > 0) {
            BankData.Loan l = data.loan(home.bank.loanId);
            l.paymentsMade = l.paymentsTotal;
            l.penalty = 0;
            l.partialPaid = 0;
            l.closed = true;
            CollectorEntity.dismiss(p, l.id, true);
        }

        int net = price - debt - utilities;
        if (net > 0) {
            com.mavmavcat.domkredit.bank.Wallet.earn(p, net, "продажа дома");
        }

        UUID newOwner = UUID.nameUUIDFromBytes(("domkredit-buyer:" + buyer + ":" + sale.houseId).getBytes());
        if (home.bank != null) {
            home.bank.owner = newOwner;
            home.bank.loanId = -1;
            home.bank.repairState = 0;
            home.bank.soldTo = buyer;
            home.bank.utilOwed = 0;
            home.bank.utilOff = false;
            home.bank.utilPaused = false;
        } else {
            home.own.owner = newOwner;
            home.own.repairState = 0;
            home.own.soldTo = buyer;
            home.own.utilOwed = 0;
            home.own.utilOff = false;
            home.own.utilPaused = false;
        }

        data.sales.remove(sale);
        data.setDirty();
        moveIn(server, home, buyer);
        p.level().playSound(null, p.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.3F);
        String msg = "Сделка закрыта: «"
            + home.title
            + "» — покупатель "
            + buyer
            + ", цена "
            + BankService.money(price, sale.currency)
            + (debt > 0 ? ". Кредит закрыт (" + debt + ")" : "")
            + (utilities > 0 ? ". Долг за коммуналку удержан (" + utilities + ")" : "")
            + ". Вам — "
            + BankService.money(net, sale.currency)
            + " на карту.";
        ModChat.send(p, tag(msg));
        return msg;
    }

    private static void moveIn(MinecraftServer server, SaleService.Home home, String buyer) {
        LawService.forget(home.id);
    }

    public static void tick(MinecraftServer server) {
        if (server.getTickCount() % 20 == 13) {
            BankData data = BankData.get(server);
            long t = now(server);
            boolean changed = false;

            for (BankData.Sale sale : data.sales) {
                ServerPlayer p = server.getPlayerList().getPlayer(sale.owner);
                switch (sale.state) {
                    case 1:
                        boolean coming = p != null
                            && !p.level()
                                .getEntitiesOfClass(AppraiserEntity.class, p.getBoundingBox().inflate(128.0), e -> e.houseId() == sale.houseId)
                                .isEmpty();
                        if (!coming && (t >= sale.due || server.getTickCount() % 200 == 13)) {
                            sale.state = 0;
                            changed = true;
                        }
                        break;
                    case 2:
                        if (t >= sale.until) {
                            sale.state = 0;
                            changed = true;
                            if (p != null) {
                                ModChat.send(p, tag("Срок оценки дома истёк. Для продажи вызовите оценщика заново."));
                            }
                        }
                        break;
                    case 3:
                        if (t >= sale.due && p != null) {
                            sale.state = 4;
                            sale.buyer = BUYERS[p.getRandom().nextInt(BUYERS.length)];
                            sale.offer = Math.max(1, (int)Math.round(sale.value * (0.9 + p.getRandom().nextDouble() * 0.15)));
                            changed = true;
                            ModChat.send(
                                p,
                                tag(
                                    "Покупатель найден! "
                                        + sale.buyer
                                        + " предлагает "
                                        + BankService.money(sale.offer, sale.currency)
                                        + ". Решите в приложении «Продажа»."
                                )
                            );
                            p.level().playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 1.0F, 1.4F);
                        }
                }
            }

            if (data.sales.removeIf(s -> s.state == 0) || changed) {
                data.setDirty();
            }
        }
    }

    public static JsonArray json(ServerPlayer p) {
        MinecraftServer server = p.level().getServer();
        BankData data = BankData.get(server);
        long t = now(server);
        JsonArray out = new JsonArray();
        List<Integer> ids = new ArrayList<>();

        for (BankData.OwnedHouse h : data.housesOf(p.getUUID())) {
            ids.add(h.id);
        }

        for (BankData.SelfBuilt s : data.selfBuilt) {
            if (s.owner.equals(p.getUUID()) && s.state == 9) {
                ids.add(s.id);
            }
        }

        for (int id : ids) {
            SaleService.Home home = home(data, p, id);
            if (home != null) {
                BankData.Sale sale = data.sale(id);
                JsonObject j = new JsonObject();
                j.addProperty("id", id);
                j.addProperty("title", home.title);
                j.addProperty("self", home.self);
                j.addProperty("type", home.bank != null ? HouseType.byId(home.bank.type).ordinal() : -1);
                j.addProperty("furnished", home.bank != null && home.bank.furnished);
                j.addProperty("x", home.center.getX());
                j.addProperty("z", home.center.getZ());
                j.addProperty("cur", home.currency);
                j.addProperty("debt", debt(data, home));
                String why = sellable(server, home);
                if (why != null) {
                    j.addProperty("blocked", why);
                }

                j.addProperty("state", sale == null ? 0 : sale.state);
                if (sale != null) {
                    j.addProperty("value", sale.value);
                    j.addProperty("bank", Math.max(1, (int)Math.floor(sale.value * 0.65)));
                    j.addProperty("left", (sale.state == 2 ? sale.until : sale.due) - t);
                    j.addProperty("offer", sale.offer);
                    j.addProperty("buyer", sale.buyer);
                }

                out.add(j);
            }
        }

        return out;
    }

    private record Home(
        int id, boolean self, String title, String dim, BlockPos door, BlockPos center, int currency, BankData.OwnedHouse bank, BankData.SelfBuilt own
    ) {
    }
}

package com.mavmavcat.domkredit.bank;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.ModItems;
import com.mavmavcat.domkredit.house.HouseType;
import com.mavmavcat.domkredit.law.LawService;
import com.mavmavcat.domkredit.law.Search;
import com.mavmavcat.domkredit.rail.Country;
import com.mavmavcat.domkredit.rail.RailConfig;
import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.ChatFormatting;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * Кредо — единственные деньги Кредитограда. Лежат на карте (счёт в банке) и бывают наличными: монета 1, купюры 10, 100 и 1000.
 * 1 кредо стоит столько же, сколько раньше стоил медный слиток, поэтому старые цены и долги переводятся точно.
 * <p>
 * Руда — товар, а не деньги: банк и обменники покупают её за кредо. Медью, железом и золотом заплатить нельзя — их сначала
 * продают банку. Если на карте не хватает, при оплате банк сам покупает у игрока алмаз или изумруд (это можно выключить):
 * уходит только сумма покупки, остаток — на карту, а не медью в карманы.
 * <p>
 * В Штайнбурге все цены в кредо пересчитываются в талеры по курсу дня ({@link #foreign}): сначала платят талеры
 * (наличные, потом счёт), а нехватку банк списывает с карты в кредо.
 */
public final class Wallet extends SavedData {
    public static final Codec<Wallet> CODEC = CompoundTag.CODEC.xmap(Wallet::fromTag, Wallet::toTag);
    public static final SavedDataType<Wallet> TYPE = new SavedDataType<>("domkredit_wallet", Wallet::new, CODEC, null);
    /** Номер кредо в общем списке валют (0–4 — руды). */
    public static final int CUR = 5;
    public static final String SIGN = "₭";
    public static final String TSIGN = "₮";
    /** Штрафы раньше считали в золоте: одно золото — 16 кредо. */
    public static final int FINE = 16;
    public static final int[] NOTE = new int[]{1000, 100, 10, 1};
    /** Наценка банка, когда руду покупают у него. */
    public static final double ORE_SELL = 0.05;
    private static final int LOG = 24;
    /** Кому сейчас отвечает сервер: цены в ответах — в деньгах той страны, где стоит игрок. */
    private static ServerPlayer viewer;
    private final Map<UUID, Wallet.Account> accounts = new HashMap<>();

    public static Wallet get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    public static Wallet.Account of(ServerPlayer p) {
        return get(p.level().getServer()).accounts.computeIfAbsent(p.getUUID(), k -> new Wallet.Account());
    }

    /** Счёт хозяина, даже если его сейчас нет в игре. */
    public static Wallet.Account of(MinecraftServer server, UUID id) {
        return get(server).accounts.computeIfAbsent(id, k -> new Wallet.Account());
    }

    public static void as(ServerPlayer p) {
        viewer = p;
    }

    private static void dirty(ServerPlayer p) {
        get(p.level().getServer()).setDirty();
    }

    public static Item note(int i) {
        return switch (i) {
            case 0 -> ModItems.KREDO_1000;
            case 1 -> ModItems.KREDO_100;
            case 2 -> ModItems.KREDO_10;
            default -> ModItems.KREDO;
        };
    }

    /** Достоинство монеты или купюры; 0 — не кредо. */
    public static int noteValue(Item item) {
        for (int i = 0; i < NOTE.length; i++) {
            if (item == note(i)) {
                return NOTE[i];
            }
        }

        return 0;
    }

    public static MutableComponent tag(String text) {
        return Component.literal("[Карта] ").withStyle(ChatFormatting.GREEN).append(Component.literal(text).withStyle(ChatFormatting.WHITE));
    }

    // ---------------------------------------------------------------- сколько есть

    public static int cash(ServerPlayer p) {
        long n = 0L;
        for (int i = 0; i < NOTE.length; i++) {
            n += (long)BankService.count(p, note(i)) * NOTE[i];
        }

        return (int)Math.min(Integer.MAX_VALUE / 2, n);
    }

    /** Свои кредо: карта и наличные. */
    public static int have(ServerPlayer p) {
        return (int)Math.min(Integer.MAX_VALUE / 2, (long)of(p).kredo + cash(p));
    }

    /** Сколько банк даст за руду в карманах. */
    public static int ore(ServerPlayer p) {
        long n = 0L;
        for (int c = 0; c < 5; c++) {
            n += (long)BankService.count(p, HouseType.currencyItem(c)) * BankService.COPPER_VALUE[c];
        }

        return (int)Math.min(Integer.MAX_VALUE / 2, n);
    }

    /** Что банк сам купит при оплате: только алмазы и изумруды. */
    private static final int[] GEMS = new int[]{2, 3};

    /** Руда при себе, а у задержанного — и та, что лежит на складе изъятого: ею платят адвокату и за ущерб. */
    private static int ores(ServerPlayer p, int c) {
        Item it = HouseType.currencyItem(c);
        return BankService.count(p, it) + (LawService.jailed(p) ? Search.stock(p, it) : 0);
    }

    private static void takeOres(ServerPlayer p, int c, int n) {
        Item it = HouseType.currencyItem(c);
        int got = BankService.take(p, it, n);
        if (got < n && LawService.jailed(p)) {
            Search.draw(p, it, n - got);
        }
    }

    /** Наличные при обыске — сразу на карту и на счёт в талерах. Сколько; пусто — денег не было. */
    public static String seize(ServerPlayer p) {
        int n = cash(p);
        int t = BankService.count(p, ModItems.TALER);
        if (n <= 0 && t <= 0) {
            return "";
        }

        deposit(p);
        return (n > 0 ? n + " " + SIGN : "") + (n > 0 && t > 0 ? " и " : "") + (t > 0 ? t + " " + TSIGN : "");
    }

    /** Сколько банк даст за алмазы и изумруды в карманах. */
    public static int gems(ServerPlayer p) {
        long n = 0L;
        for (int c : GEMS) {
            n += (long)ores(p, c) * BankService.COPPER_VALUE[c];
        }

        return (int)Math.min(Integer.MAX_VALUE / 2, n);
    }

    /** Сколько игрок может заплатить в кредо: карта, наличные и (если разрешено) алмазы с изумрудами. */
    public static int able(ServerPlayer p) {
        return (int)Math.min(Integer.MAX_VALUE / 2, (long)have(p) + (of(p).ore ? gems(p) : 0));
    }

    public static int talers(ServerPlayer p) {
        return of(p).taler + BankService.count(p, ModItems.TALER);
    }

    // ---------------------------------------------------------------- страна и цены

    public static boolean abroad(ServerPlayer p) {
        return Country.away(p);
    }

    /** Цена в талерах за границей: по курсу дня и чуть дешевле, чем дома, — в Штайнбурге жить выгодно. */
    public static int foreign(MinecraftServer server, int kredo) {
        return kredo <= 0 ? 0 : Math.max(1, (int)Math.ceil(kredo * RailConfig.get().foreignPrice / Country.get(server).rate - 1.0E-9));
    }

    /** Сумма словами той страны, где игрок: «120 ₭» дома, «48 ₮» в Штайнбурге. */
    public static String text(ServerPlayer p, int kredo) {
        return p != null && abroad(p) ? foreign(p.level().getServer(), kredo) + " " + TSIGN : kredo + " " + SIGN;
    }

    /** То же для того, кому сейчас отвечает сервер. */
    public static String text(int kredo) {
        return text(viewer != null && !viewer.isRemoved() ? viewer : null, kredo);
    }

    // ---------------------------------------------------------------- оплата

    /** Хватит ли на покупку; null — да, иначе что сказать. */
    public static String lacks(ServerPlayer p, int kredo) {
        if (abroad(p)) {
            return lacksTaler(p, foreign(p.level().getServer(), kredo));
        }

        if (able(p) >= kredo) {
            return null;
        }

        int ore = ore(p);
        return "Не хватает: нужно " + kredo + " " + SIGN + ", у вас " + have(p) + " " + SIGN
            + (ore > 0 ? ". Руды на " + ore + " " + SIGN + " — продайте её в «Банке»: рудой не платят." : ".");
    }

    /**
     * Оплата в кредо: карта, потом наличные, потом алмаз или изумруд, который банк купит сам. За границей та же покупка списывается талерами по курсу.
     *
     * @return null — оплачено, иначе причина отказа (ничего не списано)
     */
    public static String pay(ServerPlayer p, int kredo, String what) {
        if (kredo <= 0) {
            return null;
        }

        if (abroad(p)) {
            return payTaler(p, foreign(p.level().getServer(), kredo), what);
        }

        String why = lacks(p, kredo);
        if (why != null) {
            return why;
        }

        spend(p, kredo, what);
        return null;
    }

    /** Списать кредо, когда уже ясно, что их хватает. */
    private static void spend(ServerPlayer p, int kredo, String what) {
        spend(p, kredo, what, false);
    }

    private static void spend(ServerPlayer p, int kredo, String what, boolean any) {
        Wallet.Account a = of(p);
        int own = have(p);
        if (own < kredo) {
            melt(p, kredo - own, any ? BY_VALUE : GEMS);
        }

        int card = Math.min(a.kredo, kredo);
        a.kredo -= card;
        if (kredo > card) {
            takeCash(p, kredo - card);
        }

        a.log("−" + kredo + " " + SIGN + " · " + what);
        dirty(p);
    }

    /** Банк покупает ровно столько руды, чтобы хватило: начинает с дешёвой, лишнее с последнего слитка — на карту. */
    private static void melt(ServerPlayer p, int need, int[] ores) {
        Wallet.Account a = of(p);
        int got = 0;
        StringBuilder sold = new StringBuilder();
        // один слиток, которого хватает, лучше горсти мелочи: берём самый дешёвый из подходящих
        int single = -1;
        for (int c : ores) {
            if (BankService.COPPER_VALUE[c] >= need && ores(p, c) > 0) {
                single = c;
                break;
            }
        }

        for (int c : single >= 0 ? new int[]{single} : ores) {
            int v = BankService.COPPER_VALUE[c];
            int n = Math.min(ores(p, c), (need - got + v - 1) / v);
            if (n > 0) {
                takeOres(p, c, n);
                got += n * v;
                sold.append(sold.isEmpty() ? "" : ", ").append(BankService.money(n, c));
            }

            if (got >= need) {
                break;
            }
        }

        a.kredo += got;
        ModChat.send(
            p, tag("Банк купил у вас: " + sold + " → " + got + " " + SIGN + (got > need ? ". Остаток " + (got - need) + " " + SIGN + " — на карте." : "."))
        );
    }

    private static final int[] BY_VALUE = new int[]{4, 0, 1, 2, 3};

    /** Взять наличные; сдача — на карту. */
    private static void takeCash(ServerPlayer p, int kredo) {
        int left = kredo;
        for (int i = 0; i < NOTE.length && left > 0; i++) {
            int n = Math.min(BankService.count(p, note(i)), left / NOTE[i]);
            if (n > 0) {
                BankService.take(p, note(i), n);
                left -= n * NOTE[i];
            }
        }

        for (int i = NOTE.length - 1; i >= 0 && left > 0; i--) {
            if (BankService.count(p, note(i)) > 0) {
                BankService.take(p, note(i), 1);
                of(p).kredo += NOTE[i] - left;
                left = 0;
            }
        }
    }

    /** Перевод своих кредо (карта и наличные) на биржу и обратно — без пересчёта в талеры. */
    public static int move(ServerPlayer p, int kredo, String what) {
        int n = Math.min(kredo, have(p));
        if (n > 0) {
            spend(p, n, what);
        }

        return Math.max(0, n);
    }

    /** Действия из приложения «Банк». */
    public static String act(ServerPlayer p, int op, int a, int b) {
        return switch (op) {
            case 1 -> withdraw(p, a);
            case 2 -> deposit(p);
            case 3 -> takeTalers(p);
            case 4 -> sellOre(p, a, b);
            case 5 -> buyOre(p, a, b);
            case 6 -> buyTalers(p, a);
            case 7 -> sellTalers(p, a);
            case 8 -> autoOre(p);
            default -> null;
        };
    }

    /** Коллекторы и пристав: сколько есть, но не больше долга. */
    public static int seize(ServerPlayer p, int upTo, String what) {
        int n = Math.min(upTo, (int)Math.min(Integer.MAX_VALUE / 2, (long)have(p) + ore(p)));
        if (n > 0) {
            // приставы не выбирают: забирают и медь с железом
            spend(p, n, what, true);
        }

        return Math.max(0, n);
    }

    public static String lacksTaler(ServerPlayer p, int talers) {
        int have = talers(p);
        if (have >= talers) {
            return null;
        }

        int kredo = cardPrice(p, talers - have);
        return able(p) >= kredo
            ? null
            : "Не хватает: нужно " + talers + " " + TSIGN + ", у вас " + have + " " + TSIGN + " и " + have(p) + " " + SIGN + " на карте (нужно ещё " + kredo + " " + SIGN + ").";
    }

    /** Во сколько кредо обойдутся талеры при оплате картой: курс и комиссия банка. */
    public static int cardPrice(ServerPlayer p, int talers) {
        return (int)Math.ceil(talers * Country.get(p.level().getServer()).rate * (1.0 + RailConfig.get().cardCommission) - 1.0E-9);
    }

    /** Оплата в талерах: наличные, счёт в талерах, остальное — картой в кредо по курсу. */
    public static String payTaler(ServerPlayer p, int talers, String what) {
        if (talers <= 0) {
            return null;
        }

        String why = lacksTaler(p, talers);
        if (why != null) {
            return why;
        }

        Wallet.Account a = of(p);
        int coins = Math.min(talers, BankService.count(p, ModItems.TALER));
        BankService.take(p, ModItems.TALER, coins);
        int left = talers - coins;
        int acc = Math.min(left, a.taler);
        a.taler -= acc;
        left -= acc;
        a.log("−" + talers + " " + TSIGN + " · " + what);
        dirty(p);
        if (left > 0) {
            int kredo = cardPrice(p, left);
            spend(p, kredo, what + " (" + left + " " + TSIGN + " картой)");
            ModChat.send(
                p,
                tag("Талеров не хватило: " + left + " " + TSIGN + " → " + kredo + " " + SIGN + " с карты (комиссия " + Math.round(RailConfig.get().cardCommission * 100.0) + "%).")
            );
        }

        return null;
    }

    // ---------------------------------------------------------------- доход

    public static void earn(ServerPlayer p, int kredo, String what) {
        if (kredo > 0) {
            Wallet.Account a = of(p);
            a.kredo += kredo;
            a.log("+" + kredo + " " + SIGN + " · " + what);
            dirty(p);
        }
    }

    public static void earn(MinecraftServer server, UUID owner, int kredo, String what) {
        if (kredo > 0) {
            Wallet.Account a = of(server, owner);
            a.kredo += kredo;
            a.log("+" + kredo + " " + SIGN + " · " + what);
            get(server).setDirty();
        }
    }

    public static void earnTaler(ServerPlayer p, int talers, String what) {
        if (talers > 0) {
            Wallet.Account a = of(p);
            a.taler += talers;
            a.log("+" + talers + " " + TSIGN + " · " + what);
            dirty(p);
        }
    }

    /** Возврат за отменённый заказ: туда же, откуда платили, — в деньгах этой страны. */
    public static void refund(ServerPlayer p, int kredo, String what) {
        if (abroad(p)) {
            earnTaler(p, foreign(p.level().getServer(), kredo), what);
        } else {
            earn(p, kredo, what);
        }
    }

    // ---------------------------------------------------------------- банк: снять, внести, обменять

    public static void giveCash(ServerPlayer p, int kredo) {
        int left = kredo;
        for (int i = 0; i < NOTE.length; i++) {
            int n = left / NOTE[i];
            left -= n * NOTE[i];
            while (n > 0) {
                int k = Math.min(64, n);
                BankService.give(p, new ItemStack(note(i), k));
                n -= k;
            }
        }
    }

    public static String withdraw(ServerPlayer p, int kredo) {
        Wallet.Account a = of(p);
        int n = kredo < 0 ? a.kredo : kredo;
        if (n <= 0 || a.kredo < n) {
            return "На карте " + a.kredo + " " + SIGN + " — столько снять нельзя.";
        }

        if (n > 64000) {
            return "За раз банкомат выдаёт до 64 000 " + SIGN + ".";
        }

        a.kredo -= n;
        a.log("−" + n + " " + SIGN + " · снятие наличных");
        dirty(p);
        giveCash(p, n);
        coin(p, 0.9F);
        return "Выдано наличными: " + n + " " + SIGN + ".";
    }

    public static String deposit(ServerPlayer p) {
        int n = cash(p);
        int t = BankService.count(p, ModItems.TALER);
        if (n <= 0 && t <= 0) {
            return "Наличных нет.";
        }

        for (int i = 0; i < NOTE.length; i++) {
            BankService.take(p, note(i), BankService.count(p, note(i)));
        }

        BankService.take(p, ModItems.TALER, t);
        Wallet.Account a = of(p);
        a.kredo += n;
        a.taler += t;
        String sum = (n > 0 ? n + " " + SIGN : "") + (n > 0 && t > 0 ? " и " : "") + (t > 0 ? t + " " + TSIGN : "");
        a.log("+" + sum + " · внесение наличных");
        dirty(p);
        coin(p, 1.3F);
        return "Зачислено на карту: " + sum + ".";
    }

    public static String takeTalers(ServerPlayer p) {
        Wallet.Account a = of(p);
        int n = Math.min(a.taler, 640);
        if (n <= 0) {
            return "На счёте нет талеров.";
        }

        a.taler -= n;
        a.log("−" + n + " " + TSIGN + " · снятие наличных");
        dirty(p);
        int left = n;
        while (left > 0) {
            int k = Math.min(64, left);
            BankService.give(p, new ItemStack(ModItems.TALER, k));
            left -= k;
        }

        coin(p, 0.9F);
        return "Выдано наличными: " + n + " " + TSIGN + ".";
    }

    /** Продать руду банку: amount &lt; 0 — всю такую; ore &lt; 0 — вообще всю руду. */
    public static String sellOre(ServerPlayer p, int ore, int amount) {
        int got = 0;
        StringBuilder sb = new StringBuilder();
        for (int c = 0; c < 5; c++) {
            if (ore >= 0 && c != ore) {
                continue;
            }

            int have = BankService.count(p, HouseType.currencyItem(c));
            int n = amount < 0 ? have : Math.min(amount, have);
            if (n > 0) {
                BankService.take(p, HouseType.currencyItem(c), n);
                got += n * BankService.COPPER_VALUE[c];
                sb.append(sb.isEmpty() ? "" : ", ").append(BankService.money(n, c));
            }
        }

        if (got <= 0) {
            return "Такой руды у вас нет.";
        }

        earn(p, got, "продажа руды");
        coin(p, 1.3F);
        String msg = "Банк купил: " + sb + " → +" + got + " " + SIGN + " на карту.";
        ModChat.send(p, tag(msg));
        return msg;
    }

    public static int oreCost(int ore, int amount) {
        return (int)Math.ceil((double)amount * BankService.COPPER_VALUE[ore] * (1.0 + ORE_SELL) - 1.0E-9);
    }

    /** Купить руду у банка (для крафта): дороже на 5%. */
    public static String buyOre(ServerPlayer p, int ore, int amount) {
        if (ore < 0 || ore > 4 || amount <= 0 || amount > 640) {
            return "Выберите руду и количество.";
        }

        int cost = oreCost(ore, amount);
        if (have(p) < cost) {
            return "Не хватает: нужно " + cost + " " + SIGN + ", у вас " + have(p) + " " + SIGN + ".";
        }

        spend(p, cost, "покупка руды");
        ItemStack out = new ItemStack(HouseType.currencyItem(ore), amount);
        while (!out.isEmpty()) {
            BankService.give(p, out.split(out.getMaxStackSize()));
        }

        coin(p, 1.1F);
        String msg = "Куплено: " + BankService.money(amount, ore) + " за " + cost + " " + SIGN + ".";
        ModChat.send(p, tag(msg));
        return msg;
    }

    /** Кредо → талеры на счёт, по курсу дня с наценкой обменника. Можно заранее, перед поездкой. */
    public static String buyTalers(ServerPlayer p, int talers) {
        if (talers <= 0 || talers > 100000) {
            return "Сколько талеров купить?";
        }

        int cost = talerCost(p.level().getServer(), talers);
        if (able(p) < cost) {
            return "Не хватает: нужно " + cost + " " + SIGN + ", у вас " + have(p) + " " + SIGN + ".";
        }

        spend(p, cost, "покупка талеров");
        earnTaler(p, talers, "обмен по курсу");
        coin(p, 1.2F);
        String msg = "Куплено " + talers + " " + TSIGN + " за " + cost + " " + SIGN + " (курс " + Country.fmt(Country.get(p.level().getServer()).rate) + ") — на счёте.";
        ModChat.send(p, tag(msg));
        return msg;
    }

    public static int talerCost(MinecraftServer server, int talers) {
        return (int)Math.ceil(talers * Country.get(server).rate * (1.0 + RailConfig.get().exchangeSpread) - 1.0E-9);
    }

    public static int talerWorth(MinecraftServer server, int talers) {
        return (int)Math.floor(talers * Country.get(server).rate * (1.0 - RailConfig.get().exchangeSpread) + 1.0E-9);
    }

    /** Талеры (счёт и наличные) → кредо на карту; talers &lt; 0 — все. */
    public static String sellTalers(ServerPlayer p, int talers) {
        int have = talers(p);
        int n = talers < 0 ? have : talers;
        if (n <= 0 || have < n) {
            return "У вас " + have + " " + TSIGN + ".";
        }

        Wallet.Account a = of(p);
        int acc = Math.min(a.taler, n);
        a.taler -= acc;
        BankService.take(p, ModItems.TALER, n - acc);
        int got = talerWorth(p.level().getServer(), n);
        a.log("−" + n + " " + TSIGN + " · обмен по курсу");
        earn(p, got, "обмен талеров");
        coin(p, 1.2F);
        String msg = "Обменяно " + n + " " + TSIGN + " → " + got + " " + SIGN + " на карту (курс " + Country.fmt(Country.get(p.level().getServer()).rate) + ").";
        ModChat.send(p, tag(msg));
        return msg;
    }

    public static String autoOre(ServerPlayer p) {
        Wallet.Account a = of(p);
        a.ore = !a.ore;
        dirty(p);
        return a.ore ? "Теперь, если на карте не хватит, банк купит у вас алмаз или изумруд." : "Алмазы и изумруды при оплате больше не трогаем.";
    }

    private static void coin(ServerPlayer p, float pitch) {
        p.level().playSound(null, p.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.9F, pitch);
    }

    // ---------------------------------------------------------------- телефон и сохранение

    public static JsonObject json(ServerPlayer p) {
        MinecraftServer server = p.level().getServer();
        Wallet.Account a = of(p);
        Country co = Country.get(server);
        JsonObject o = new JsonObject();
        o.addProperty("card", a.kredo);
        o.addProperty("cash", cash(p));
        o.addProperty("ore", ore(p));
        o.addProperty("auto", a.ore);
        o.addProperty("able", able(p));
        o.addProperty("taler", a.taler);
        o.addProperty("tcash", BankService.count(p, ModItems.TALER));
        o.addProperty("rate", co.rate);
        o.addProperty("was", co.yesterday);
        o.addProperty("spread", RailConfig.get().exchangeSpread);
        o.addProperty("com", RailConfig.get().cardCommission);
        o.addProperty("factor", RailConfig.get().foreignPrice);
        o.addProperty("city", RailConfig.get().cityPrices);
        o.addProperty("abroad", abroad(p));
        // сколько игрок может заплатить в деньгах этой страны
        o.addProperty("ableT", talers(p) + (int)Math.floor(able(p) / (co.rate * (1.0 + RailConfig.get().cardCommission))));
        JsonArray log = new JsonArray();
        for (String s : a.log) {
            log.add(s);
        }

        o.add("log", log);
        return o;
    }

    private static Wallet fromTag(CompoundTag tag) {
        Wallet w = new Wallet();
        CompoundTag list = tag.getCompoundOrEmpty("accounts");
        for (String k : list.keySet()) {
            try {
                w.accounts.put(UUID.fromString(k), Wallet.Account.load(list.getCompoundOrEmpty(k)));
            } catch (IllegalArgumentException e) {
                // битая запись — пропускаем, остальные счета целы
            }
        }

        return w;
    }

    private CompoundTag toTag() {
        CompoundTag list = new CompoundTag();
        this.accounts.forEach((k, v) -> list.put(k.toString(), v.save()));
        CompoundTag tag = new CompoundTag();
        tag.put("accounts", list);
        return tag;
    }

    public static final class Account {
        public int kredo;
        public int taler;
        /** Банк сам покупает алмаз или изумруд, если на карте не хватает. */
        public boolean ore = true;
        final List<String> log = new ArrayList<>();

        void log(String s) {
            this.log.add(0, s);
            while (this.log.size() > LOG) {
                this.log.remove(this.log.size() - 1);
            }
        }

        CompoundTag save() {
            CompoundTag c = new CompoundTag();
            c.putInt("kredo", this.kredo);
            c.putInt("taler", this.taler);
            c.putBoolean("ore", this.ore);
            ListTag l = new ListTag();
            for (String s : this.log) {
                l.add(StringTag.valueOf(s));
            }

            c.put("log", l);
            return c;
        }

        static Wallet.Account load(CompoundTag c) {
            Wallet.Account a = new Wallet.Account();
            a.kredo = Math.max(0, c.getIntOr("kredo", 0));
            a.taler = Math.max(0, c.getIntOr("taler", 0));
            a.ore = c.getBooleanOr("ore", true);
            for (Tag t : c.getListOrEmpty("log")) {
                t.asString().ifPresent(a.log::add);
            }

            return a;
        }
    }

    /** Короткая запись больших сумм для узких мест телефона. */
    public static String brief(int n) {
        return n < 10000 ? String.valueOf(n) : String.format(Locale.ROOT, n < 100000 ? "%.1fк" : "%.0fк", n / 1000.0);
    }
}

package com.mavmavcat.domkredit.diia;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mavmavcat.domkredit.law.LawService;
import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.entity.InspectorEntity;
import com.mavmavcat.domkredit.entity.ModNpc;
import com.mavmavcat.domkredit.house.Blueprint;
import com.mavmavcat.domkredit.house.BuildManager;
import com.mavmavcat.domkredit.house.HouseType;
import com.mavmavcat.domkredit.rail.Travel;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemLore;

public final class DiiaService {
    public static final long DAY = 24000L;
    public static final int FEE_GOLD = 3;
    public static final int COPIES_PAPER = 5;
    public static final int CERT_GOLD = 1;
    public static final int DEADLINE_DAYS = 3;
    /** Держмито та довідка, кредо. */
    public static final int FEE = 48;
    public static final int CERT = 16;
    private static final Map<UUID, String> LAST_SCAN = new HashMap<>();
    private static final Map<Integer, Blueprint> SNAPSHOTS = new HashMap<>();

    private DiiaService() {
    }

    private static long now(MinecraftServer s) {
        return BankService.now(s);
    }

    private static void tell(ServerPlayer p, String text) {
        ModChat.send(p, BankService.diia(text));
    }

    public static String stateTitle(int state) {
        return switch (state) {
            case 0 -> "Виявлено незареєстроване житло";
            case 1 -> "Чернетка заяви: сплатіть держмито";
            case 2 -> "Держмито сплачено: надайте копії документів";
            case 3 -> "Заява на розгляді";
            case 4 -> "Потрібна довідка з ЦНАП";
            case 5 -> "Очікуйте інспектора";
            case 6 -> "Інспектор на об'єкті";
            case 7 -> "Огляд не пройдено";
            case 8 -> "Акт огляду підписано: отримайте свідоцтво";
            case 9 -> "Зареєстровано ✔";
            default -> "?";
        };
    }

    private static BankData.SelfBuilt recordAt(BankData data, ServerPlayer p, BlockPos pos) {
        String dim = p.level().dimension().identifier().toString();

        for (BankData.SelfBuilt s : data.selfBuilt) {
            if (s.owner.equals(p.getUUID()) && s.dimension.equals(dim) && s.contains(pos)) {
                return s;
            }
        }

        return null;
    }

    private static boolean insideBankHouse(BankData data, ServerLevel level, BlockPos pos) {
        String dim = level.dimension().identifier().toString();

        for (BankData.OwnedHouse h : data.houses) {
            if (h.placed && h.dimension.equals(dim)) {
                Blueprint b = HouseType.byId(h.type).blueprint(h.furnished);
                BlockPos a = BuildManager.toWorld(h.origin, h.rotation, b, 0, b.minY, 0);
                BlockPos c = BuildManager.toWorld(h.origin, h.rotation, b, b.width - 1, b.height, b.depth - 1);
                if (pos.getX() >= Math.min(a.getX(), c.getX())
                    && pos.getX() <= Math.max(a.getX(), c.getX())
                    && pos.getZ() >= Math.min(a.getZ(), c.getZ())
                    && pos.getZ() <= Math.max(a.getZ(), c.getZ())
                    && pos.getY() >= a.getY()
                    && pos.getY() <= c.getY()) {
                    return true;
                }
            }
        }

        return false;
    }

    public static String apply(ServerPlayer p) {
        MinecraftServer server = p.level().getServer();
        BankData data = BankData.get(server);
        if (data.fines(p.getUUID()) > 0) {
            return "Спочатку сплатіть штрафи (" + com.mavmavcat.domkredit.bank.Wallet.text(p, data.fines(p.getUUID())) + ").";
        }

        ServerLevel level = p.level();
        BlockPos pos = p.blockPosition();
        if (com.mavmavcat.domkredit.rail.Country.foreignAt(pos.getX(), pos.getZ())) {
            return "Відмовлено: це територія " + com.mavmavcat.domkredit.rail.RailConfig.get().countryOf
                + ". Дія реєструє тільки будинки вдома; за кордоном житло можна лише купити в ратуші.";
        }

        if (level == server.overworld() && city(server, pos)) {
            return "Відмовлено: це міська будівля. Дія реєструє тільки ваш власний дім.";
        }

        if (insideBankHouse(data, level, pos)) {
            return "Цей будинок куплено в банку — він уже зареєстрований.";
        }

        DwellingScanner.Report r = DwellingScanner.scan(level, pos);
        LAST_SCAN.put(p.getUUID(), r.valid() ? "Техпаспорт: " + r.summary() + " " + String.join(" ", r.notes) : "Відмовлено. " + String.join(" ", r.problems));
        if (!r.valid()) {
            return "Відмовлено: об'єкт не є житлом. " + r.problems.get(0);
        }

        BankData.SelfBuilt s = recordAt(data, p, pos);
        if (s == null) {
            String dim = level.dimension().identifier().toString();

            for (BankData.SelfBuilt other : data.selfBuilt) {
                if (other.dimension.equals(dim) && other.contains(pos) && other.state == 9) {
                    return "Відмовлено: цей будинок уже зареєстровано на іншого власника (№" + other.number + ").";
                }
            }
        }

        if (s != null && s.state >= 1 && s.state != 7) {
            return "Заяву №" + s.number + " вже подано: " + stateTitle(s.state) + ".";
        }

        if (s == null) {
            s = new BankData.SelfBuilt();
            s.id = data.newId();
            s.owner = p.getUUID();
            data.selfBuilt.add(s);
        }

        s.dimension = level.dimension().identifier().toString();
        s.inside = pos;
        s.min = r.min;
        s.max = r.max;
        s.volume = r.volume;
        s.area = r.floorArea;
        s.number = 100000 + p.getRandom().nextInt(900000);
        s.state = 1;
        s.report = r.summary();
        data.setDirty();
        tell(p, "Заяву №" + s.number + " створено. Техпаспорт: " + r.summary());
        tell(p, "Наступний крок: сплатіть держмито " + com.mavmavcat.domkredit.bank.Wallet.text(p, FEE) + ".");
        return "Заяву створено! Далі — держмито " + com.mavmavcat.domkredit.bank.Wallet.text(p, FEE) + ".";
    }

    public static String payFee(ServerPlayer p, int id) {
        BankData data = BankData.get(p.level().getServer());
        BankData.SelfBuilt s = data.selfBuilt(id);
        if (s == null || !s.owner.equals(p.getUUID()) || s.state != 1) {
            return "Заяву не знайдено або крок уже пройдено.";
        }

        String lack = com.mavmavcat.domkredit.bank.Wallet.pay(p, FEE, "держмито");
        if (lack != null) {
            return lack;
        }

        s.state = 2;
        data.setDirty();
        return "Держмито сплачено. Тепер надайте 5 копій документів (папір).";
    }

    public static String submitCopies(ServerPlayer p, int id) {
        MinecraftServer server = p.level().getServer();
        BankData data = BankData.get(server);
        BankData.SelfBuilt s = data.selfBuilt(id);
        if (s == null || !s.owner.equals(p.getUUID()) || s.state != 2) {
            return "Заяву не знайдено або крок уже пройдено.";
        }

        if (BankService.count(p, Items.PAPER) < 5) {
            return "Потрібно 5 аркушів паперу — копії паспорта, техпаспорта і ще трьох довідок.";
        }

        BankService.take(p, Items.PAPER, 5);
        s.state = 3;
        s.due = now(server) + 12000L + p.getRandom().nextInt(24000);
        data.setDirty();
        return "Документи прийнято. Заява в черзі на розгляд (до 1,5 дня).";
    }

    public static String payExtraCert(ServerPlayer p, int id) {
        MinecraftServer server = p.level().getServer();
        BankData data = BankData.get(server);
        BankData.SelfBuilt s = data.selfBuilt(id);
        if (s == null || !s.owner.equals(p.getUUID()) || s.state != 4) {
            return "Довідка зараз не потрібна.";
        }

        String lack = com.mavmavcat.domkredit.bank.Wallet.pay(p, CERT, "довідка з ЦНАП");
        if (lack != null) {
            return lack;
        }

        s.extraCertDone = true;
        s.state = 3;
        s.due = now(server) + 12000L;
        data.setDirty();
        return "Довідку з ЦНАП отримано. Заява повернулась на розгляд (пів дня).";
    }

    public static String reinspect(ServerPlayer p, int id) {
        MinecraftServer server = p.level().getServer();
        BankData data = BankData.get(server);
        BankData.SelfBuilt s = data.selfBuilt(id);
        if (s == null || !s.owner.equals(p.getUUID()) || s.state != 7) {
            return "Повторний огляд зараз не потрібен.";
        }

        if (data.fines(p.getUUID()) > 0) {
            return "Спочатку сплатіть штрафи.";
        }

        s.state = 5;
        s.due = now(server) + 12000L;
        data.setDirty();
        return "Повторний огляд призначено. Будьте вдома через пів дня.";
    }

    public static String takeCertificate(ServerPlayer p, int id) {
        MinecraftServer server = p.level().getServer();
        BankData data = BankData.get(server);
        BankData.SelfBuilt s = data.selfBuilt(id);
        if (s != null && s.owner.equals(p.getUUID()) && s.state == 8) {
            ServerLevel level = BuildManager.levelOf(server, dummy(s));
            Blueprint snap = Blueprint.snapshot(level, s.min, s.max);
            s.snapshot = snap.save();
            SNAPSHOTS.remove(s.id);
            s.state = 9;
            data.setDirty();
            ItemStack cert = new ItemStack(Items.PAPER);
            cert.set(DataComponents.ITEM_NAME, Component.literal("Свідоцтво про право власності №" + s.number));
            cert.set(DataComponents.RARITY, Rarity.RARE);
            cert.set(
                DataComponents.LORE,
                new ItemLore(
                    List.of(
                        Component.literal("Власник: " + p.getName().getString()).withStyle(st -> st.withItalic(false).withColor(ChatFormatting.GRAY)),
                        Component.literal("Адреса: " + s.inside.getX() + ", " + s.inside.getY() + ", " + s.inside.getZ())
                            .withStyle(st -> st.withItalic(false).withColor(ChatFormatting.GRAY)),
                        Component.literal("Площа: " + s.area + " м², об'єм " + s.volume).withStyle(st -> st.withItalic(false).withColor(ChatFormatting.GRAY)),
                        Component.literal("Видано через Дію").withStyle(st -> st.withItalic(false).withColor(ChatFormatting.AQUA))
                    )
                )
            );
            BankService.give(p, cert);
            p.level().playSound(null, p.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.2F);
            tell(p, "Вітаємо! Будинок зареєстровано. Тепер Дія.Відновлення відбудує його, якщо щось трапиться.");
            return "Свідоцтво видано! Будинок зареєстровано.";
        } else {
            return "Свідоцтво ще не готове.";
        }
    }

    public static String payFines(ServerPlayer p) {
        BankData data = BankData.get(p.level().getServer());
        int owed = data.fines(p.getUUID());
        if (owed <= 0) {
            return "Штрафів немає.";
        }

        String lack = com.mavmavcat.domkredit.bank.Wallet.pay(p, owed, "штрафи");
        if (lack != null) {
            return lack;
        }

        data.clearFines(p.getUUID(), BankData.Fine.PAID);
        return "Штрафи сплачено: " + com.mavmavcat.domkredit.bank.Wallet.text(p, owed) + ". Дякуємо!";
    }

    private static BankData.OwnedHouse dummy(BankData.SelfBuilt s) {
        BankData.OwnedHouse h = new BankData.OwnedHouse();
        h.dimension = s.dimension;
        return h;
    }

    public static String finishInspection(ServerPlayer p, int id) {
        MinecraftServer server = p.level().getServer();
        BankData data = BankData.get(server);
        BankData.SelfBuilt s = data.selfBuilt(id);
        if (s == null) {
            return "Заяву не знайдено. Дивно.";
        } else {
            ServerLevel level = BuildManager.levelOf(server, dummy(s));
            DwellingScanner.Report r = DwellingScanner.scan(level, s.inside);
            if (r.valid()) {
                s.state = 8;
                s.min = r.min;
                s.max = r.max;
                s.volume = r.volume;
                s.area = r.floorArea;
                s.report = r.summary();
                data.setDirty();
                return "Все відповідає нормам. Акт підписано — забирайте свідоцтво в Дії!";
            } else {
                s.state = 7;
                s.report = String.join(" ", r.problems);
                Fines.give(server, p.getUUID(), 2 * com.mavmavcat.domkredit.bank.Wallet.FINE, Fines.INSPECT, "Будинок не пройшов огляд: " + r.problems.get(0), s.inside, s.id);
                data.setDirty();
                return "Огляд не пройдено: " + String.join(" ", r.problems) + " Штраф — " + com.mavmavcat.domkredit.bank.Wallet.text(p, 2 * com.mavmavcat.domkredit.bank.Wallet.FINE) + ". Виправте й замовте повторний огляд у Дії.";
            }
        }
    }

    public static String finishProtocol(ServerPlayer p, int id) {
        MinecraftServer server = p.level().getServer();
        BankData data = BankData.get(server);
        BankData.SelfBuilt s = data.selfBuilt(id);
        // пока инспектор шёл, запись могли снять или игрок успел подать заявление: раньше штраф выписывался всё равно
        if (s == null || !s.owner.equals(p.getUUID())) {
            return "Перепрошую, помилка: за цією адресою вашого самобуду немає. Протокол не складаю, гарного дня!";
        }

        if (s.state != 0) {
            s.finesIssued = Math.max(0, s.finesIssued - 1);
            data.setDirty();
            return "Бачу в Дії вашу заяву на реєстрацію. Тоді все гаразд — обійдемося без протоколу.";
        }

        String wrong = mistake(server, data, s);
        if (wrong != null) {
            s.state = -1;
            data.setDirty();
            return "Перепрошую, помилка в реєстрі: " + wrong + " Протокол не складаю.";
        }

        int fine = 4 * com.mavmavcat.domkredit.bank.Wallet.FINE * Math.max(1, s.finesIssued);
        Fines.give(server, p.getUUID(), fine, Fines.HOME, "Самобуд: ви живете в будинку, якого немає в реєстрі.", s.inside, s.id);
        return "Протокол про самовільне будівництво складено. Штраф " + com.mavmavcat.domkredit.bank.Wallet.text(p, fine) + ". Зареєструйте будинок у Дії — після заяви цей штраф можна оскаржити.";
    }

    /** Почему запись о самострое ошибочна; null — всё верно. Незагруженное место ошибкой не считаем. */
    static String mistake(MinecraftServer server, BankData data, BankData.SelfBuilt s) {
        ServerLevel level = BuildManager.levelOf(server, dummy(s));
        if (level == server.overworld() && com.mavmavcat.domkredit.rail.Country.foreignAt(s.inside.getX(), s.inside.getZ())) {
            return "ця адреса за кордоном.";
        }

        if (insideBankHouse(data, level, s.inside) || attached(data, s.owner, level, s.min, s.max, s.id) != null) {
            return "це частина вже зареєстрованого будинку.";
        }

        if (!level.hasChunkAt(s.inside)) {
            return null;
        }

        if (alien(level, s.inside)) {
            return "це не ваше будівництво.";
        }

        DwellingScanner.Report r = DwellingScanner.scan(level, s.inside);
        return !r.enclosed || r.beds < 1 ? "за цією адресою вже ніхто не живе." : null;
    }

    /** Дом игрока: купленный в банке или зарегистрированный. */
    public static boolean ownHome(MinecraftServer server, BankData data, UUID owner, BlockPos pos) {
        for (BankData.OwnedHouse h : data.houses) {
            if (h.placed && h.owner.equals(owner) && h.dimension.equals("minecraft:overworld")
                && BuildManager.bounds(BuildManager.blueprintOf(server.overworld(), h), h.origin, h.rotation).inflatedBy(2).isInside(pos)) {
                return true;
            }
        }

        for (BankData.SelfBuilt s : data.selfBuilt) {
            if (s.owner.equals(owner) && s.state >= 1 && s.contains(pos)) {
                return true;
            }
        }

        return false;
    }

    /** Пристройка, подвал или второй этаж дома, который уже оформлен: своя запись ей не нужна. */
    private static BankData.SelfBuilt attached(BankData data, UUID owner, ServerLevel level, BlockPos min, BlockPos max, int except) {
        String dim = level.dimension().identifier().toString();
        for (BankData.SelfBuilt s : data.selfBuilt) {
            if (s.id != except && s.owner.equals(owner) && s.state >= (except < 0 ? 0 : 1) && s.dimension.equals(dim)
                && min.getX() <= s.max.getX() + 2 && max.getX() >= s.min.getX() - 2
                && min.getZ() <= s.max.getZ() + 2 && max.getZ() >= s.min.getZ() - 2
                && min.getY() <= s.max.getY() + 2 && max.getY() >= s.min.getY() - 2) {
                return s;
            }
        }

        for (BankData.OwnedHouse h : data.houses) {
            if (h.placed && h.owner.equals(owner) && h.dimension.equals(dim)) {
                var b = BuildManager.bounds(BuildManager.blueprintOf(level, h), h.origin, h.rotation);
                if (min.getX() <= b.maxX() + 2 && max.getX() >= b.minX() - 2 && min.getZ() <= b.maxZ() + 2 && max.getZ() >= b.minZ() - 2
                    && min.getY() <= b.maxY() + 2 && max.getY() >= b.minY() - 2) {
                    return BANK;
                }
            }
        }

        return null;
    }

    /** Заглушка: пристройка к дому из банка. */
    private static final BankData.SelfBuilt BANK = new BankData.SelfBuilt();

    /** Городское здание: участок, электростанция, суд с колонией. Хозяин у них один — Кредитоград. */
    private static boolean city(MinecraftServer server, BlockPos pos) {
        for (int[] b : new int[][]{com.mavmavcat.domkredit.law.PoliceHouse.box(server), com.mavmavcat.domkredit.grid.GridService.box(server)}) {
            if (b != null && pos.getX() >= b[0] && pos.getX() <= b[2] && pos.getZ() >= b[1] && pos.getZ() <= b[3]) {
                return true;
            }
        }

        return com.mavmavcat.domkredit.law.Campus.inside(server, pos.getX(), pos.getZ()) || com.mavmavcat.domkredit.law.Rada.inside(server, pos.getX(), pos.getZ());
    }

    /** Чужое здание: за границей, в деревне или руинах мира, в участке или на электростанции. Самобудом игрока оно не бывает. */
    private static boolean alien(ServerLevel level, BlockPos pos) {
        MinecraftServer server = level.getServer();
        if (level == server.overworld()) {
            if (com.mavmavcat.domkredit.rail.Country.foreignAt(pos.getX(), pos.getZ())) {
                return true;
            }

            if (city(server, pos)) {
                return true;
            }
        }

        return level.structureManager().getStructureWithPieceAt(pos, s -> true).isValid();
    }

    private static String spot(BlockPos p) {
        return p.getX() + ", " + p.getY() + ", " + p.getZ();
    }

    public static void onSleep(ServerPlayer p, BlockPos bed) {
        MinecraftServer server = p.level().getServer();
        BankData data = BankData.get(server);
        ServerLevel level = p.level();
        if (alien(level, bed) || LawService.jailed(p)) {
            return;
        }

        BankData.SelfBuilt known = recordAt(data, p, bed);
        long day = now(server) / 24000L;
        if (known != null && known.state == 0 && known.lastNight != day) {
            known.nights++;
            known.lastNight = day;
            if (known.nights == 2) {
                // одна ночёвка — ещё не жильё: срок пошёл только теперь
                known.due = now(server) + 72000L;
                tell(p, "Ви ночуєте в незареєстрованому будинку вже другу ніч (адреса " + spot(known.inside) + "). Тепер це житло: подайте заяву в «Дія → Мій дім» протягом 3 днів, інакше прийде інспектор — штраф " + com.mavmavcat.domkredit.bank.Wallet.text(p, 64) + ".");
            }

            data.setDirty();
        }

        if (!insideBankHouse(data, level, bed) && known == null) {
            String dim = level.dimension().identifier().toString();

            for (BankData.SelfBuilt other : data.selfBuilt) {
                if (other.dimension.equals(dim) && other.contains(bed)) {
                    return;
                }
            }

            DwellingScanner.Report r = null;

            for (BlockPos start : new BlockPos[]{bed.above(), bed.north(), bed.south(), bed.east(), bed.west()}) {
                DwellingScanner.Report t = DwellingScanner.scan(level, start);
                if (t.enclosed) {
                    r = t;
                    break;
                }
            }

            if (r != null && r.valid() && attached(data, p.getUUID(), level, r.min, r.max, -1) == null) {
                BankData.SelfBuilt s = new BankData.SelfBuilt();
                s.nights = 1;
                s.lastNight = day;
                s.id = data.newId();
                s.owner = p.getUUID();
                s.dimension = level.dimension().identifier().toString();
                s.inside = bed.above();
                s.min = r.min;
                s.max = r.max;
                s.volume = r.volume;
                s.area = r.floorArea;
                s.state = 0;
                s.due = now(server) + 72000L;
                s.report = r.summary();
                data.selfBuilt.add(s);
                data.setDirty();
                tell(
                    p,
                    "Ви ночували в будинку, якого немає в реєстрі (адреса " + spot(bed) + "). Одна ніч — не біда. Якщо збираєтеся тут жити, подайте заяву в «Дія → Мій дім»."
                );
            }
        }
    }

    public static void tick(MinecraftServer server) {
        if (server.getTickCount() % 20 == 7) {
            BankData data = BankData.get(server);
            long t = now(server);
            Fines.tick(server, data, t);

            for (BankData.SelfBuilt s : data.selfBuilt) {
                ServerPlayer p = server.getPlayerList().getPlayer(s.owner);
                // раньше Дія записывала в самобуд гостиницу и деревенский дом, где игрок просто ночевал
                if (s.state == 0 && server.getTickCount() % 200 == 7) {
                    ServerLevel at = BuildManager.levelOf(server, dummy(s));
                    if (at.hasChunkAt(s.inside) ? alien(at, s.inside) : at == server.overworld() && com.mavmavcat.domkredit.rail.Country.foreignAt(s.inside.getX(), s.inside.getZ())) {
                        s.state = -1;
                        data.setDirty();
                        if (p != null) {
                            tell(p, "Помилку виправлено: житло за адресою " + s.inside.getX() + ", " + s.inside.getY() + ", " + s.inside.getZ() + " — не ваше будівництво. Запис видалено, штрафу не буде.");
                        }
                    }
                }

                switch (s.state) {
                    case 0:
                        if (s.nights < 2) {
                            // переночевал один раз и ушёл: через неделю запись исчезает сама
                            if (t >= s.due + 96000L) {
                                s.state = -1;
                                data.setDirty();
                            }

                            break;
                        }

                        if (!s.reminded && p != null && t >= s.due - 24000L && t < s.due) {
                            s.reminded = true;
                            data.setDirty();
                            tell(p, "Нагадування: завтра до вас прийде інспектор. Будинок за адресою " + spot(s.inside) + " не зареєстровано — подайте заяву сьогодні, і штрафу не буде.");
                        }

                        if (t >= s.due && p != null) {
                            if (t / 24000L - s.lastNight > 6L) {
                                // здесь давно не ночуют — это уже не жильё
                                s.state = -1;
                                data.setDirty();
                                continue;
                            }

                            if (far(p, s)) {
                                // хозяин в другом измерении или за границей — инспектор зайдёт, когда он вернётся (срок при этом не двигается)
                                continue;
                            }

                            ServerLevel level = BuildManager.levelOf(server, dummy(s));
                            if (level.hasChunkAt(s.inside) && mistake(server, data, s) != null) {
                                s.state = -1;
                                data.setDirty();
                                continue;
                            }

                            s.finesIssued++;
                            s.due = t + 48000L;
                            data.setDirty();
                            sendInspector(p, s, false);
                        }
                    case 1:
                    case 2:
                    case 4:
                    default:
                        break;
                    case 3:
                        if (t >= s.due) {
                            if (!s.extraCertDone && p != null && p.getRandom().nextFloat() < 0.4F) {
                                s.state = 4;
                                if (p != null) {
                                    tell(p, "По заяві №" + s.number + " потрібна додаткова довідка про відсутність заборгованості з ЦНАП (" + com.mavmavcat.domkredit.bank.Wallet.text(p, CERT) + ").");
                                }
                            } else {
                                s.state = 5;
                                s.due = t + 12000L;
                                if (p != null) {
                                    tell(p, "Заяву №" + s.number + " розглянуто. Призначено огляд: будьте вдома через пів дня.");
                                }
                            }

                            data.setDirty();
                        }
                        break;
                    case 5:
                        if (t >= s.due && p != null) {
                            if (p.level().dimension().identifier().toString().equals(s.dimension) && p.blockPosition().closerThan(s.inside, 48.0)) {
                                s.state = 6;
                                data.setDirty();
                                sendInspector(p, s, true);
                            } else if (com.mavmavcat.domkredit.rail.Country.away(p)) {
                                s.due = t + 24000L;
                                data.setDirty();
                                tell(p, "Ви за кордоном — огляд будинку перенесено на завтра без штрафу.");
                            } else {
                                Fines.give(server, p.getUUID(), com.mavmavcat.domkredit.bank.Wallet.FINE, Fines.NOSHOW, "Інспектор прийшов на огляд і нікого не застав.", s.inside, s.id);
                                s.due = t + 24000L;
                                data.setDirty();
                                tell(p, "Інспектор не застав вас удома. Штраф за неявку — " + com.mavmavcat.domkredit.bank.Wallet.text(p, com.mavmavcat.domkredit.bank.Wallet.FINE) + ". Огляд перенесено на завтра.");
                            }
                        }
                        break;
                    case 6:
                        if (p != null
                            && server.getTickCount() % 200 == 7
                            && p.level().getEntitiesOfClass(InspectorEntity.class, p.getBoundingBox().inflate(128.0)).isEmpty()) {
                            s.state = 5;
                            s.due = t + 6000L;
                            data.setDirty();
                        }
                }

                if (s.state == 9 && s.repairState == 1 && t >= s.repairDue && !BuildManager.isBuilding(s.id) && s.snapshot != null) {
                    ServerLevel level = BuildManager.levelOf(server, dummy(s));
                    Blueprint b = snapshotOf(server, s);
                    s.repairState = 2;
                    data.setDirty();
                    int number = s.repairNumber;
                    UUID owner = s.owner;
                    BuildManager.start(level, s.id, b, b.snapshotOrigin(s.min), 0, false, restored -> {
                        ServerPlayer op = server.getPlayerList().getPlayer(owner);
                        if (op != null) {
                            tell(op, "Заяву №" + number + " виконано! Ваш будинок відновлено (" + restored + " блоків).");
                        }
                    });
                }
            }

            data.selfBuilt.removeIf(sx -> sx.state < 0);
        }
    }

    private static boolean far(ServerPlayer p, BankData.SelfBuilt s) {
        return !p.level().dimension().identifier().toString().equals(s.dimension) || com.mavmavcat.domkredit.rail.Country.away(p);
    }

    private static void sendInspector(ServerPlayer p, BankData.SelfBuilt s, boolean inspection) {
        InspectorEntity e = ModNpc.spawn(ModEntities.INSPECTOR, p, s.inside);
        if (e != null) {
            e.setup(s.id, inspection, InspectorEntity.NAMES[p.getRandom().nextInt(InspectorEntity.NAMES.length)]);
            tell(
                p,
                inspection
                    ? "До вас прямує інспектор для огляду будинку за заявою №" + s.number + "."
                    : "До вас прямує інспектор: будинок досі не зареєстровано."
            );
            p.level().playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 1.0F, 0.8F);
        }
    }

    public static void reset() {
        SNAPSHOTS.clear();
        LAST_SCAN.clear();
    }

    public static Blueprint snapshotOf(MinecraftServer server, BankData.SelfBuilt s) {
        return SNAPSHOTS.computeIfAbsent(s.id, k -> Blueprint.load(s.snapshot, server.registryAccess().lookupOrThrow(Registries.BLOCK)));
    }

    public static int damage(MinecraftServer server, BankData.SelfBuilt s) {
        if (s.snapshot == null) {
            return 0;
        }

        ServerLevel level = BuildManager.levelOf(server, dummy(s));
        Blueprint b = snapshotOf(server, s);
        return BuildManager.damage(level, b, b.snapshotOrigin(s.min), 0);
    }

    public static String requestRepair(ServerPlayer p, BankData.SelfBuilt s) {
        MinecraftServer server = p.level().getServer();
        BankData data = BankData.get(server);
        if (data.fines(p.getUUID()) > 0) {
            return "Відмовлено: спочатку сплатіть штрафи.";
        }

        if (s.state != 9) {
            return "Відновлення доступне лише для зареєстрованих будинків.";
        }

        if (s.repairState == 1) {
            return "Заяву №" + s.repairNumber + " вже розглядають.";
        }

        int dmg = damage(server, s);
        if (dmg < 0) {
            return "Немає зв'язку з об'єктом. Підійдіть ближче до будинку.";
        }

        if (dmg == 0) {
            return "Пошкоджень не виявлено. Будинок цілий!";
        }

        if (com.mavmavcat.domkredit.war.WarService.scarred(server.overworld(), s.min.getX(), s.min.getZ(), s.max.getX(), s.max.getZ())) {
            return "Це наслідки обстрілу — міська бригада вже відновлює будинок безкоштовно. Заява не потрібна.";
        }

        s.repairState = 1;
        s.repairNumber = 100000 + p.getRandom().nextInt(900000);
        int days = 3 + p.getRandom().nextInt(3);
        s.repairDue = now(server) + days * 24000L;
        data.setDirty();
        tell(p, "Заяву №" + s.repairNumber + " прийнято. Пошкоджено блоків: " + dmg + ". Строк: " + days + " дн.");
        return "Заяву прийнято! Відновлять протягом " + days + " днів.";
    }

    public static JsonObject json(ServerPlayer p) {
        MinecraftServer server = p.level().getServer();
        BankData data = BankData.get(server);
        long t = now(server);
        JsonObject o = new JsonObject();
        o.addProperty("fines", data.fines(p.getUUID()));
        o.add("book", Fines.json(server, data, p.getUUID()));
        o.addProperty("scan", LAST_SCAN.getOrDefault(p.getUUID(), ""));
        JsonArray arr = new JsonArray();

        for (BankData.SelfBuilt s : data.selfBuilt) {
            if (s.owner.equals(p.getUUID())) {
                JsonObject j = new JsonObject();
                j.addProperty("id", s.id);
                j.addProperty("state", s.state);
                j.addProperty("title", stateTitle(s.state));
                j.addProperty("number", s.number);
                j.addProperty("x", s.inside.getX());
                j.addProperty("y", s.inside.getY());
                j.addProperty("z", s.inside.getZ());
                j.addProperty("left", s.due - t);
                j.addProperty("far", far(p, s));
                j.addProperty("nights", s.nights);
                j.addProperty("report", s.report);
                j.addProperty("area", s.area);
                j.addProperty("repair", s.repairState);
                j.addProperty("repairLeft", s.repairDue - t);
                j.addProperty("repairNo", s.repairNumber);
                j.addProperty("damage", s.state == 9 ? damage(server, s) : 0);
                j.addProperty("blocks", s.snapshot == null ? 1 : Math.max(1, s.snapshot.getIntArray("data").map(a -> a.length / 2).orElse(1)));
                j.addProperty("building", BuildManager.isBuilding(s.id));
                arr.add(j);
            }
        }

        o.add("self", arr);
        o.add("travel", Travel.json(p));
        return o;
    }
}

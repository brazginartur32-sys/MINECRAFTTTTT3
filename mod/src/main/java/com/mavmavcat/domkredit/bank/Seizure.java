package com.mavmavcat.domkredit.bank;

import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.car.CarKeysItem;
import com.mavmavcat.domkredit.entity.CollectorEntity;
import com.mavmavcat.domkredit.house.Blueprint;
import com.mavmavcat.domkredit.house.BuildManager;
import com.mavmavcat.domkredit.item.HouseDeedItem;
import com.mavmavcat.domkredit.law.LawService;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

public final class Seizure {
    public static final int CREDIT_MIN = 40;
    public static final String BANK = "Изумрудный банк";
    private static final int CHEAP_FURNITURE = 60;
    public static final long NEVER = Long.MAX_VALUE;

    private Seizure() {
    }

    public static int score(BankData data, UUID player) {
        return data.credit.getOrDefault(player, 100);
    }

    public static String grade(int score) {
        return score >= 85 ? "отличная" : (score >= 65 ? "хорошая" : (score >= 40 ? "подпорчена" : "плохая"));
    }

    public static void change(MinecraftServer server, BankData data, UUID player, int delta, String reason) {
        int before = score(data, player);
        int after = Math.max(0, Math.min(100, before + delta));
        if (after != before) {
            data.credit.put(player, after);
            data.setDirty();
            ServerPlayer p = server.getPlayerList().getPlayer(player);
            if (p != null && reason != null) {
                ModChat.send(
                    p,
                    BankService.bank("Кредитная история: " + after + "/100 — " + grade(after) + " (" + (delta > 0 ? "+" : "") + delta + ": " + reason + ").")
                        .withStyle(delta > 0 ? ChatFormatting.GREEN : ChatFormatting.RED)
                );
            }
        }
    }

    public static void dailyRecovery(MinecraftServer server, BankData data, long today, long now) {
        if (data.creditDay != today) {
            data.creditDay = today;
            data.setDirty();

            for (UUID id : new ArrayList<>(data.credit.keySet())) {
                if (score(data, id) < 100) {
                    boolean overdue = false;

                    for (BankData.Loan l : data.loansOf(id)) {
                        overdue |= !l.closed && now > l.nextDue;
                    }

                    if (!overdue) {
                        change(server, data, id, 5, null);
                    }
                }
            }
        }
    }

    public static int graceDays(BankData.Loan loan) {
        if ((loan.kind.equals("goods") || loan.kind.equals("furniture")) && loan.things.isEmpty()) {
            return -1;
        }

        return switch (loan.kind) {
            case "house" -> 4;
            case "goods" -> 1;
            case "car" -> 2;
            case "furniture" -> loan.totalDue * BankService.COPPER_VALUE[Math.max(0, Math.min(4, loan.currency))] <= 60 ? 1 : 2;
            default -> -1;
        };
    }

    public static String what(BankData data, BankData.Loan loan) {
        String t = "«" + BankService.loanTitle(data, loan) + "»";

        return switch (loan.kind) {
            case "house" -> "дом " + t;
            case "car" -> "машину " + t;
            default -> t;
        };
    }

    public static long seizeAt(BankData.Loan loan) {
        int grace = graceDays(loan);
        if (grace < 0) {
            return Long.MAX_VALUE;
        }

        long at = loan.nextDue + grace * 24000L;
        return loan.warnedAt != Long.MIN_VALUE ? Math.max(at, loan.warnedAt + 24000L) : at;
    }

    public static long seizeIn(BankData.Loan loan, long now) {
        long at = seizeAt(loan);
        return !loan.closed && at != Long.MAX_VALUE && now > loan.nextDue ? Math.max(0L, at - now) : -1L;
    }

    public static String encode(List<ItemStack> stacks, int times) {
        StringBuilder sb = new StringBuilder();

        for (ItemStack s : stacks) {
            if (!s.isEmpty()) {
                sb.append(BuiltInRegistries.ITEM.getKey(s.getItem())).append('*').append(s.getCount() * times).append(';');
            }
        }

        return sb.toString();
    }

    private static List<Seizure.Thing> decode(String s) {
        List<Seizure.Thing> out = new ArrayList<>();

        for (String part : s.split(";")) {
            int star = part.indexOf(42);
            if (star > 0) {
                Identifier key = Identifier.tryParse(part.substring(0, star));
                if (key != null && BuiltInRegistries.ITEM.containsKey(key)) {
                    try {
                        out.add(new Seizure.Thing(BuiltInRegistries.ITEM.getValue(key), Integer.parseInt(part.substring(star + 1))));
                    } catch (NumberFormatException var9) {
                    }
                }
            }
        }

        return out;
    }

    public static String warn(BankData data, BankData.Loan loan, ServerPlayer p) {
        ModChat.send(
            p,
            BankService.bank(
                    "Последнее предупреждение: не оплатите "
                        + BankService.money(loan.amountDueNow(), loan.currency)
                        + " в течение суток — банк изымет "
                        + what(data, loan)
                        + "."
                )
                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD)
        );
        return "Даём вам сутки. Не будет оплаты — заберём " + what(data, loan) + ".";
    }

    public static String seize(MinecraftServer server, BankData data, BankData.Loan loan, ServerPlayer p) {
        String what = what(data, loan);

        boolean done = switch (loan.kind) {
            case "house" -> seizeHouse(data, loan, p);
            case "car" -> seizeCar(data, loan, p);
            default -> seizeThings(data, loan, p);
        };
        if (!loan.seized) {
            loan.seized = true;
            change(server, data, loan.owner, loan.kind.equals("house") ? -35 : -20, done ? "изъятие имущества" : "попытка изъятия");
        }

        data.setDirty();
        if (!done) {
            ModChat.send(
                p, BankService.bank("Коллекторы не нашли " + what + ". Долг остаётся — они будут приходить, пока не погасите.").withStyle(ChatFormatting.RED)
            );
            return "Где " + what + "? Спрятали? Ничего, долг никуда не денется. Придём завтра.";
        }

        loan.closed = true;
        loan.paymentsMade = loan.paymentsTotal;
        loan.penalty = 0;
        loan.partialPaid = 0;
        ModChat.send(
            p,
            BankService.bank("Банк изъял " + what + " за просрочку. Кредит закрыт, выплаченное не возвращается.")
                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD)
        );
        p.level().playSound(null, p.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.6F, 0.8F);
        CollectorEntity.dismiss(p, loan.id, false);

        return switch (loan.kind) {
            case "house" -> "По решению банка дом изъят. Теперь это собственность банка — без приглашения не входить. Пару минут на сборы.";
            case "car" -> "Машину забирает эвакуатор, ключи — нам. Распишитесь вот тут.";
            default -> "Изымаем " + what + " по решению банка. Распишитесь вот тут.";
        };
    }

    private static boolean seizeHouse(BankData data, BankData.Loan loan, ServerPlayer p) {
        BankData.OwnedHouse h = data.house(loan.houseId);
        if (h == null) {
            return true;
        }

        if (!h.placed) {
            data.houses.remove(h);

            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                if (HouseDeedItem.houseId(p.getInventory().getItem(i)) == h.id) {
                    p.getInventory().setItem(i, ItemStack.EMPTY);
                }
            }

            return true;
        } else {
            h.owner = UUID.nameUUIDFromBytes(("domkredit-buyer:Изумрудный банк:" + h.id).getBytes());
            h.loanId = -1;
            h.repairState = 0;
            h.soldTo = "Изумрудный банк";
            h.utilOwed = 0;
            h.utilOff = false;
            data.sales.removeIf(s -> !s.self && s.houseId == h.id);
            LawService.forget(h.id);
            LawService.grace(p, h.id, 90);
            return true;
        }
    }

    private static boolean seizeCar(BankData data, BankData.Loan loan, ServerPlayer p) {
        BankData.OwnedCar car = null;

        for (BankData.OwnedCar c : data.cars) {
            if (c.loanId == loan.id) {
                car = c;
            }
        }

        if (car == null) {
            return true;
        }

        data.cars.remove(car);

        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack st = p.getInventory().getItem(i);
            if (st.getItem() instanceof CarKeysItem && CarKeysItem.carId(st) == car.id) {
                p.getInventory().setItem(i, ItemStack.EMPTY);
            }
        }

        return true;
    }

    private static boolean seizeThings(BankData data, BankData.Loan loan, ServerPlayer p) {
        List<Seizure.Thing> things = decode(loan.things);
        if (things.isEmpty()) {
            return false;
        }

        ServerLevel level = p.level();
        boolean placed = loan.kind.equals("furniture");
        List<BlockPos> centers = new ArrayList<>();
        Set<Long> builtIn = new HashSet<>();
        if (placed) {
            centers.add(p.blockPosition());
            String dim = level.dimension().identifier().toString();

            for (BankData.OwnedHouse h : data.houses) {
                if (h.placed && h.dimension.equals(dim) && !(h.origin.distSqr(p.blockPosition()) > 25600.0)) {
                    Blueprint b = BuildManager.blueprintOf(level, h);
                    if (h.owner.equals(p.getUUID())) {
                        centers.add(BuildManager.toWorld(h.origin, h.rotation, b, b.width / 2, 2, b.depth / 2));
                    }

                    b.forEach((x, y, z, st) -> builtIn.add(BuildManager.toWorld(h.origin, h.rotation, b, x, y, z).asLong()));
                }
            }
        }

        int found = 0;

        for (Seizure.Thing t : things) {
            int left = t.count() - BankService.take(p, t.item(), t.count());
            if (left > 0 && placed) {
                left = removePlaced(level, centers, builtIn, t.item(), left);
            }

            found += t.count() - left;
        }

        return found > 0;
    }

    private static int removePlaced(ServerLevel level, List<BlockPos> centers, Set<Long> builtIn, Item item, int left) {
        for (BlockPos c : centers) {
            for (int dx = -20; dx <= 20 && left > 0; dx++) {
                for (int dz = -20; dz <= 20 && left > 0; dz++) {
                    for (int dy = -10; dy <= 12 && left > 0; dy++) {
                        BlockPos pos = c.offset(dx, dy, dz);
                        if (!builtIn.contains(pos.asLong()) && level.isLoaded(pos)) {
                            BlockState st = level.getBlockState(pos);
                            if (!st.isAir() && st.getBlock().asItem() == item) {
                                level.destroyBlock(pos, false);
                                left--;
                            }
                        }
                    }
                }
            }
        }

        return left;
    }

    private record Thing(Item item, int count) {
    }
}

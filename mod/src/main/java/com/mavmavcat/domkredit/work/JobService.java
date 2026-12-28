package com.mavmavcat.domkredit.work;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.ModItems;
import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.bank.BankService;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;

public final class JobService {
    public static final int MAX_STRIKES = 2;
    private static final long QUICK_COOLDOWN = 12000L;
    private static final long FIRED_COOLDOWN = 72000L;
    private static final int COURIER_DAYS = 3;
    private static final int DELIVER_RADIUS = 6;

    private JobService() {
    }

    private static MutableComponent tag(String text) {
        return Component.literal("[Робота.ua] ")
            .withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.BOLD)
            .append(Component.literal(text).withStyle(s -> s.withBold(false).withColor(ChatFormatting.WHITE)));
    }

    private static long now(MinecraftServer server) {
        return BankService.now(server);
    }

    private static int count(ServerPlayer p, JobType job) {
        int n = 0;

        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (!s.isEmpty() && job.accepts.test(s)) {
                n += s.getCount();
            }
        }

        return n;
    }

    private static int take(ServerPlayer p, JobType job, int amount) {
        int left = amount;

        for (int i = 0; i < p.getInventory().getContainerSize() && left > 0; i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (!s.isEmpty() && job.accepts.test(s)) {
                int t = Math.min(left, s.getCount());
                s.shrink(t);
                left -= t;
            }
        }

        p.getInventory().setChanged();
        return amount - left;
    }

    /** Выплата. Возвращает приписку для сообщения: военная надбавка и сбор, если они есть. */
    private static String payOut(ServerPlayer p, List<JobType.Pay> pay) {
        String note = "";
        for (JobType.Pay x : pay) {
            if (x.item() == ModItems.KREDO) {
                int[] sum = com.mavmavcat.domkredit.war.WarEconomy.pay(p.level().getServer(), x.count(), false);
                com.mavmavcat.domkredit.bank.Wallet.earn(p, sum[0], "зарплата");
                note = com.mavmavcat.domkredit.war.WarEconomy.payNote(sum, com.mavmavcat.domkredit.bank.Wallet.SIGN);
            } else {
                BankService.give(p, x.stack());
            }
        }

        return note;
    }

    public static String payText(List<JobType.Pay> pay) {
        StringBuilder sb = new StringBuilder();

        for (JobType.Pay x : pay) {
            if (!sb.isEmpty()) {
                sb.append(" + ");
            }

            sb.append(x.count()).append(' ').append(name(x.item(), x.count()));
        }

        return sb.toString();
    }

    public static String plural(int n, String one, String few, String many) {
        int m100 = n % 100;
        int m10 = n % 10;
        if (m100 >= 11 && m100 <= 14) {
            return many;
        } else {
            return m10 == 1 ? one : (m10 >= 2 && m10 <= 4 ? few : many);
        }
    }

    private static String name(Item item, int n) {
        if (item == ModItems.KREDO) {
            return com.mavmavcat.domkredit.bank.Wallet.SIGN;
        } else if (item == Items.COAL) {
            return "угля";
        } else if (item == Items.COPPER_INGOT) {
            return "меди";
        } else if (item == Items.IRON_INGOT) {
            return "железа";
        } else if (item == Items.GOLD_INGOT) {
            return "золота";
        } else if (item == Items.DIAMOND) {
            return plural(n, "алмаз", "алмаза", "алмазов");
        } else {
            return item == Items.EMERALD ? plural(n, "изумруд", "изумруда", "изумрудов") : new ItemStack(item).getHoverName().getString();
        }
    }

    private static ItemStack parcel(int number, BlockPos target) {
        ItemStack s = new ItemStack(ModItems.PARCEL);
        CompoundTag t = new CompoundTag();
        t.putInt("parcel", number);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
        s.set(DataComponents.ITEM_NAME, Component.literal("Посылка №" + number));
        s.set(
            DataComponents.LORE,
            new ItemLore(
                List.of(
                    Component.literal("Получатель: X " + target.getX() + ", Z " + target.getZ())
                        .withStyle(st -> st.withItalic(false).withColor(ChatFormatting.YELLOW)),
                    Component.literal("Возьмите в руку — покажет расстояние").withStyle(st -> st.withItalic(false).withColor(ChatFormatting.GRAY)),
                    Component.literal("Хрупкое! Не терять.").withStyle(st -> st.withItalic(false).withColor(ChatFormatting.RED))
                )
            )
        );
        return s;
    }

    private static int parcelNumber(ItemStack s) {
        if (!s.is(ModItems.PARCEL)) {
            return -1;
        }

        CustomData d = s.get(DataComponents.CUSTOM_DATA);
        return d == null ? -1 : d.copyTag().getIntOr("parcel", -1);
    }

    private static int findParcel(ServerPlayer p, int number) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (parcelNumber(p.getInventory().getItem(i)) == number) {
                return i;
            }
        }

        return -1;
    }

    private static void removeParcel(ServerPlayer p, int number) {
        int slot;
        while ((slot = findParcel(p, number)) >= 0) {
            p.getInventory().setItem(slot, ItemStack.EMPTY);
        }
    }

    private static String direction(BlockPos from, BlockPos to) {
        double dx = to.getX() - from.getX();
        double dz = to.getZ() - from.getZ();
        double a = Math.toDegrees(Math.atan2(-dx, dz));
        String[] names = new String[]{"юг", "юго-запад", "запад", "северо-запад", "север", "северо-восток", "восток", "юго-восток"};
        int i = Math.floorMod(Math.round(a / 45.0), 8);
        return names[i];
    }

    private static int horizontalDistance(BlockPos a, BlockPos b) {
        double dx = a.getX() - b.getX();
        double dz = a.getZ() - b.getZ();
        return (int)Math.round(Math.sqrt(dx * dx + dz * dz));
    }

    public static String take(ServerPlayer p, JobType job) {
        MinecraftServer server = p.level().getServer();
        BankData data = BankData.get(server);
        BankData.Work w = data.work(p.getUUID(), job.id);
        long t = now(server);
        if (w.active) {
            return "Вы уже работаете здесь.";
        }

        if (t < w.cooldownUntil) {
            return "Новая заявка появится через " + hours(w.cooldownUntil - t) + ".";
        }

        switch (job.kind) {
            case QUICK:
                int have = count(p, job);
                if (have < job.quota) {
                    return "Нужно " + job.quota + " (" + job.unit + "), у вас " + have + ".";
                }

                take(p, job, job.quota);
                String note = payOut(p, job.pay);
                w.completed++;
                w.cooldownUntil = t + 12000L;
                data.setDirty();
                p.level().playSound(null, p.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0F, 1.2F);
                ModChat.send(p, tag(job.employer + ": заказ принят! Оплата: " + payText(job.pay) + note + "."));
                return "Готово! Получено: " + payText(job.pay) + note + ".";
            case CONTRACT:
                w.active = true;
                w.progress = 0;
                w.shiftsDone = 0;
                w.strikes = 0;
                w.periodDays = 4 + p.getRandom().nextInt(4);
                w.due = t + w.periodDays * 24000L;
                data.setDirty();
                p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7F, 1.3F);
                ModChat.send(
                    p,
                    tag(
                        "Вы приняты: «"
                            + job.title
                            + "» в "
                            + job.employer
                            + ". Смена — "
                            + w.periodDays
                            + " дн., норма — "
                            + job.quota
                            + " ("
                            + job.unit
                            + "). Зарплата: "
                            + payText(job.pay)
                            + "."
                    )
                );
                return "Вы приняты! Первая зарплата через " + w.periodDays + " дн.";
            case COURIER:
                if (p.level().dimension() != Level.OVERWORLD) {
                    return "Посылки выдают только в обычном мире.";
                }

                if (com.mavmavcat.domkredit.rail.Country.away(p)) {
                    return "Склад — в Кредитограде: посылку выдадут, когда вернётесь домой.";
                }

                RandomSource r = p.getRandom();
                BlockPos pos = p.blockPosition();
                int dist = 0;
                for (int i = 0; i < 40; i++) {
                    double angle = r.nextDouble() * Math.PI * 2.0;
                    dist = 1500 + r.nextInt(1001);
                    w.target = new BlockPos(pos.getX() + (int)(Math.cos(angle) * dist), 64, pos.getZ() + (int)(Math.sin(angle) * dist));
                    // за границу с чужой посылкой не пустят, а в колонию — пустят, но не выпустят
                    if (!com.mavmavcat.domkredit.rail.Country.foreignAt(w.target.getX(), w.target.getZ()) && !com.mavmavcat.domkredit.law.Campus.inside(server, w.target.getX(), w.target.getZ())) {
                        break;
                    }
                }

                w.parcel = 1000 + r.nextInt(9000);
                w.active = true;
                w.due = t + 72000L;
                data.setDirty();
                BankService.give(p, parcel(w.parcel, w.target));
                p.level().playSound(null, p.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 1.0F, 0.8F);
                ModChat.send(
                    p,
                    tag(
                        "Посылка №"
                            + w.parcel
                            + " у вас. Адрес: X "
                            + w.target.getX()
                            + ", Z "
                            + w.target.getZ()
                            + " ("
                            + dist
                            + " блоков на "
                            + direction(pos, w.target)
                            + "). Срок — 3 дня."
                    )
                );
                return "Посылка в инвентаре! Адрес: X " + w.target.getX() + ", Z " + w.target.getZ() + ".";
            default:
                return null;
        }
    }

    public static String handIn(ServerPlayer p, JobType job) {
        BankData data = BankData.get(p.level().getServer());
        BankData.Work w = data.work(p.getUUID(), job.id);
        if (job.kind != JobType.Kind.CONTRACT || !job.handIn()) {
            return null;
        }

        if (!w.active) {
            return "Сначала устройтесь на работу.";
        }

        int need = job.quota - w.progress;
        if (need <= 0) {
            return "Норма уже выполнена. Ждите зарплату в конце смены.";
        }

        int got = take(p, job, need);
        if (got == 0) {
            return "У вас нет подходящего: нужен " + job.unit + ".";
        }

        w.progress += got;
        data.setDirty();
        p.level().playSound(null, p.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 1.0F, 1.0F);
        return w.progress >= job.quota ? "Норма выполнена! Зарплата придёт в конце смены." : "Сдано " + got + ". Норма: " + w.progress + "/" + job.quota + ".";
    }

    public static String quit(ServerPlayer p, JobType job) {
        MinecraftServer server = p.level().getServer();
        BankData data = BankData.get(server);
        BankData.Work w = data.work(p.getUUID(), job.id);
        if (!w.active) {
            return "Вы здесь не работаете.";
        }

        w.active = false;
        w.cooldownUntil = now(server) + 12000L;
        if (job.kind == JobType.Kind.COURIER) {
            removeParcel(p, w.parcel);
        }

        data.setDirty();
        ModChat.send(
            p,
            tag(
                job.kind == JobType.Kind.COURIER
                    ? "Рейс отменён, посылку забрали обратно на склад."
                    : "Вы уволились из " + job.employer + ". Неоплаченная смена сгорает."
            )
        );
        return job.kind == JobType.Kind.COURIER ? "Рейс отменён." : "Вы уволились.";
    }

    public static void onKill(ServerPlayer p, LivingEntity victim) {
        if (victim instanceof Enemy) {
            BankData data = BankData.get(p.level().getServer());
            BankData.Work w = data.work(p.getUUID(), JobType.GUARD.id);
            if (w.active && w.progress < JobType.GUARD.quota) {
                w.progress++;
                data.setDirty();
                if (w.progress >= JobType.GUARD.quota) {
                    ModChat.send(p, tag("ЧОП «Щит»: норма смены выполнена! Зарплата — в конце смены."));
                    p.level().playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 1.0F, 1.2F);
                } else {
                    p.displayClientMessage(Component.literal("Охрана: " + w.progress + "/" + JobType.GUARD.quota).withStyle(ChatFormatting.AQUA), true);
                }
            }
        }
    }

    public static void tick(MinecraftServer server) {
        if (server.getTickCount() % 20 == 0) {
            BankData data = BankData.get(server);
            long t = now(server);

            for (BankData.Work w : data.work) {
                if (w.active) {
                    ServerPlayer p = server.getPlayerList().getPlayer(w.owner);
                    if (p != null) {
                        JobType job = JobType.byId(w.job);
                        if (job.kind == JobType.Kind.CONTRACT && t >= w.due) {
                            endShift(p, data, w, job, t);
                        } else if (job.kind == JobType.Kind.COURIER) {
                            courierTick(p, data, w, job, t);
                        }
                    }
                }
            }
        }
    }

    private static void endShift(ServerPlayer p, BankData data, BankData.Work w, JobType job, long t) {
        w.due = Math.max(w.due + w.periodDays * 24000L, t + 24000L);
        if (w.progress >= job.quota) {
            w.shiftsDone++;
            w.completed++;
            w.strikes = 0;
            String note = payOut(p, job.pay);
            p.level().playSound(null, p.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 1.0F, 1.0F);
            ModChat.send(p, tag(job.employer + ": зарплата за смену " + w.shiftsDone + "/" + job.shifts + " — " + payText(job.pay) + note + "."));
            if (w.shiftsDone >= job.shifts) {
                w.active = false;
                w.cooldownUntil = t + 12000L;
                String extra = payOut(p, job.bonus);
                p.level().playSound(null, p.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.0F);
                ModChat.send(p, tag("Контракт «" + job.title + "» выполнен! Премия: " + payText(job.bonus) + extra + ". Можно подписать новый в приложении «Работа»."));
            }
        } else {
            w.strikes++;
            if (w.strikes >= 2) {
                w.active = false;
                w.cooldownUntil = t + 72000L;
                ModChat.send(
                    p,
                    tag(job.employer + ": вы уволены за невыполнение нормы 2 смены подряд. Снова устроиться можно через 3 дня.").withStyle(ChatFormatting.RED)
                );
            } else {
                ModChat.send(
                    p,
                    tag(job.employer + ": норма не выполнена (" + w.progress + "/" + job.quota + "), зарплаты за смену не будет. Ещё один провал — увольнение.")
                        .withStyle(ChatFormatting.RED)
                );
            }
        }

        w.progress = 0;
        data.setDirty();
    }

    private static void courierTick(ServerPlayer p, BankData data, BankData.Work w, JobType job, long t) {
        boolean has = findParcel(p, w.parcel) >= 0;
        if (t >= w.due) {
            w.active = false;
            w.cooldownUntil = t + 12000L;
            removeParcel(p, w.parcel);
            data.setDirty();
            ModChat.send(p, tag("Срок доставки посылки №" + w.parcel + " истёк. Рейс сорван, посылку вернули на склад.").withStyle(ChatFormatting.RED));
        } else if (has && p.level().dimension() == Level.OVERWORLD) {
            int dist = horizontalDistance(p.blockPosition(), w.target);
            if (dist <= 6) {
                removeParcel(p, w.parcel);
                w.active = false;
                w.completed++;
                w.cooldownUntil = t + 12000L;
                data.setDirty();
                String note = payOut(p, job.pay);
                p.level().playSound(null, p.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.1F);
                ModChat.send(p, tag("Посылка №" + w.parcel + " доставлена! Оплата: " + payText(job.pay) + note + ". Дякуємо!"));
            } else {
                ItemStack main = p.getMainHandItem();
                ItemStack off = p.getOffhandItem();
                if (parcelNumber(main) == w.parcel || parcelNumber(off) == w.parcel) {
                    p.displayClientMessage(
                        Component.literal(
                                "Посылка №"
                                    + w.parcel
                                    + ": "
                                    + dist
                                    + " блоков на "
                                    + direction(p.blockPosition(), w.target)
                                    + " · осталось "
                                    + hours(w.due - t)
                            )
                            .withStyle(ChatFormatting.YELLOW),
                        true
                    );
                }
            }
        }
    }

    private static String hours(long ticks) {
        long d = ticks / 24000L;
        long h = ticks % 24000L / 1000L;
        return d > 0L ? d + " дн. " + h + " ч" : Math.max(1L, h) + " ч";
    }

    public static JsonArray json(ServerPlayer p) {
        MinecraftServer server = p.level().getServer();
        BankData data = BankData.get(server);
        long t = now(server);
        JsonArray out = new JsonArray();

        for (JobType job : JobType.values()) {
            BankData.Work w = null;

            for (BankData.Work x : data.work) {
                if (x.owner.equals(p.getUUID()) && x.job.equals(job.id)) {
                    w = x;
                }
            }

            JsonObject j = new JsonObject();
            j.addProperty("active", w != null && w.active);
            j.addProperty("progress", w == null ? 0 : w.progress);
            j.addProperty("shifts", w == null ? 0 : w.shiftsDone);
            j.addProperty("strikes", w == null ? 0 : w.strikes);
            j.addProperty("period", w == null ? 0 : w.periodDays);
            j.addProperty("left", w == null ? 0L : w.due - t);
            j.addProperty("cooldown", w == null ? 0L : Math.max(0L, w.cooldownUntil - t));
            j.addProperty("completed", w == null ? 0 : w.completed);
            j.addProperty("have", job.handIn() ? count(p, job) : 0);
            if (w != null && job.kind == JobType.Kind.COURIER && w.active) {
                j.addProperty("tx", w.target.getX());
                j.addProperty("tz", w.target.getZ());
                j.addProperty("parcel", w.parcel);
                j.addProperty("hasParcel", findParcel(p, w.parcel) >= 0);
                j.addProperty("dist", horizontalDistance(p.blockPosition(), w.target));
                j.addProperty("dir", direction(p.blockPosition(), w.target));
            }

            out.add(j);
        }

        return out;
    }
}

package com.mavmavcat.domkredit.diia;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.bank.Wallet;
import com.mavmavcat.domkredit.law.LawData;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Штрафы: у каждого есть причина, адрес и день, каждый можно оспорить.
 * <p>До 1.29 Дія хранила одну сумму, и понять, за что штраф, было нельзя — даже самой Дії. Такие штрафы списаны.
 */
public final class Fines {
    /** Самобуд без регистрации. */
    public static final String HOME = "home";
    /** Инспектор никого не застал. */
    public static final String NOSHOW = "noshow";
    /** Дом не прошёл осмотр. */
    public static final String INSPECT = "inspect";
    /** Протокол полиции и приговоры. */
    public static final String POLICE = "police";
    /** Приговор суда: обжаловать в Дії нельзя. */
    public static final String COURT = "court";
    public static final String TICKET = "ticket";
    public static final String BORDER = "border";
    /** Сколько игровых дней можно оспорить уже оплаченный штраф. */
    private static final long APPEAL_DAYS = 5L;
    private static final long DAY = 24000L;

    private Fines() {
    }

    private static void tell(ServerPlayer p, String text) {
        ModChat.send(p, BankService.diia(text));
    }

    public static BankData.Fine give(MinecraftServer server, UUID owner, int amount, String kind, String reason, BlockPos pos, int ref) {
        return BankData.get(server).addFine(owner, amount, kind, reason, pos, ref, BankService.now(server) / DAY);
    }

    public static BankData.Fine give(ServerPlayer p, int amount, String kind, String reason) {
        return give(p.level().getServer(), p.getUUID(), amount, kind, reason, null, -1);
    }

    /** Миры до 1.29: полицейскую часть долга объясняем, остальное — без объяснений — списываем. */
    public static void onJoin(ServerPlayer p) {
        MinecraftServer server = p.level().getServer();
        BankData data = BankData.get(server);
        int odd = data.unexplained(p.getUUID());
        if (odd <= 0) {
            return;
        }

        LawData law = LawData.get(server);
        LawData.Record rec = law.record(p.getUUID());
        int police = Math.min(odd, rec.fineAmount);
        int left = data.fines(p.getUUID()) - odd;
        if (left > 0) {
            data.fines.put(p.getUUID(), left);
        } else {
            data.fines.remove(p.getUUID());
        }

        if (police > 0) {
            give(p, police, POLICE, "Незаконне проникнення в чужий дім — протокол поліції.");
        }

        if (odd > police) {
            BankData.Fine f = give(p, odd - police, HOME, "Старий штраф: Дія не зберегла, за що його виписано.");
            f.note = "Скасовано: штраф без пояснення недійсний.";
            data.close(f, BankData.Fine.CANCELLED);
            tell(p, "Перевірили архів: штраф " + Wallet.text(p, odd - police) + " було виписано без жодного пояснення. Його скасовано, вибачте за клопіт! Тепер біля кожного штрафу видно, за що він, де й коли, а незгоду можна подати кнопкою «Оскаржити».");
        }

        data.setDirty();
    }

    // ------------------------------------------------------------------ жалоба

    public static String appeal(ServerPlayer p, int id) {
        MinecraftServer server = p.level().getServer();
        BankData data = BankData.get(server);
        BankData.Fine f = data.fine(id);
        if (f == null || !f.owner.equals(p.getUUID())) {
            return "Такого штрафу немає.";
        }

        if (f.appeal > 0L) {
            return "Скаргу вже розглядають.";
        }

        if (!f.note.isEmpty() || f.state == BankData.Fine.CANCELLED || f.state == BankData.Fine.SERVED) {
            return "Цю справу вже закрито.";
        }

        long now = BankService.now(server);
        if (f.state == BankData.Fine.PAID && now / DAY - f.day > APPEAL_DAYS) {
            return "Строк оскарження минув: " + APPEAL_DAYS + " днів.";
        }

        if (f.kind.equals(COURT)) {
            return "Це вирок суду — Дія його не скасовує.";
        }

        f.appeal = now + 3000L + p.getRandom().nextInt(4000);
        data.setDirty();
        return "Скаргу подано. Відповідь — сьогодні ж, за кілька ігрових годин. Поки її розглядають, прострочення не рахується.";
    }

    /** Есть ли жалоба на рассмотрении: пока она лежит, срок оплаты не идёт. */
    public static boolean pending(BankData data, UUID owner) {
        for (BankData.Fine f : data.book) {
            if (f.appeal > 0L && f.owner.equals(owner) && f.state == BankData.Fine.OWED) {
                return true;
            }
        }

        return false;
    }

    static void tick(MinecraftServer server, BankData data, long now) {
        for (BankData.Fine f : data.book) {
            ServerPlayer p = f.appeal > 0L && now >= f.appeal ? server.getPlayerList().getPlayer(f.owner) : null;
            if (p == null) {
                continue;
            }

            f.appeal = 0L;
            String why = mercy(server, data, p, f);
            boolean paid = f.state == BankData.Fine.PAID;
            if (why != null) {
                f.note = "Скасовано: " + why;
                data.close(f, BankData.Fine.CANCELLED);
                if (paid) {
                    Wallet.refund(p, f.amount, "повернення штрафу");
                }

                tell(p, "Скаргу задоволено: штраф " + Wallet.text(p, f.amount) + " скасовано" + (paid ? ", гроші повернено" : "") + ". Підстава: " + why);
            } else {
                f.note = "Скаргу відхилено: " + deny(f);
                tell(p, "Скаргу відхилено, штраф " + Wallet.text(p, f.amount) + " лишається. " + deny(f));
            }

            data.setDirty();
            break;
        }
    }

    /** Почему штраф надо отменить; null — выписан верно. */
    private static String mercy(MinecraftServer server, BankData data, ServerPlayer p, BankData.Fine f) {
        switch (f.kind) {
            case HOME, INSPECT, NOSHOW -> {
                BankData.SelfBuilt s = data.selfBuilt(f.ref);
                if (s == null) {
                    return "за цією адресою немає вашого самобуду.";
                }

                String wrong = DiiaService.mistake(server, data, s);
                if (wrong != null) {
                    s.state = -1;
                    return wrong;
                }

                if (s.state >= 1 && s.state != 7 && f.kind.equals(HOME)) {
                    return "ви подали заяву на реєстрацію — порушення усунено.";
                }

                if (s.state == 9 || s.state == 8) {
                    return "будинок уже пройшов огляд.";
                }

                return null;
            }
            case POLICE -> {
                return f.pos != null && DiiaService.ownHome(server, data, p.getUUID(), f.pos) ? "це ваш власний будинок." : null;
            }
            default -> {
                return null;
            }
        }
    }

    private static String deny(BankData.Fine f) {
        return switch (f.kind) {
            case HOME -> "Ви живете в будинку, який не зареєстровано. Подайте заяву — «Дія → Мій дім» — і скаржтеся знову: штраф скасують.";
            case INSPECT -> "Будинок досі не відповідає нормам.";
            case NOSHOW -> "Інспектор справді нікого не застав.";
            case TICKET -> "Контролер склав протокол: квитка не було.";
            case BORDER -> "Порушення зафіксовано на кордоні.";
            default -> "Протокол складено за викликом мешканців.";
        };
    }

    static JsonArray json(MinecraftServer server, BankData data, UUID owner) {
        JsonArray out = new JsonArray();
        long now = BankService.now(server);
        for (BankData.Fine f : data.finesOf(owner)) {
            JsonObject o = new JsonObject();
            o.addProperty("id", f.id);
            o.addProperty("sum", f.amount);
            o.addProperty("why", f.reason);
            o.addProperty("where", f.pos == null ? "" : f.pos.getX() + ", " + f.pos.getY() + ", " + f.pos.getZ());
            o.addProperty("day", f.day + 1L);
            o.addProperty("state", f.state);
            o.addProperty("note", f.note);
            o.addProperty("wait", f.appeal > 0L ? Math.max(1L, f.appeal - now) : 0L);
            o.addProperty(
                "can",
                f.appeal == 0L && f.note.isEmpty() && !f.kind.equals(COURT)
                    && (f.state == BankData.Fine.OWED || f.state == BankData.Fine.PAID && now / DAY - f.day <= APPEAL_DAYS)
            );
            out.add(o);
        }

        return out;
    }
}

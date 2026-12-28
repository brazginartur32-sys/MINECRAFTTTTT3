package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.ModChat;
import com.mavmavcat.domkredit.bank.BankData;
import com.mavmavcat.domkredit.bank.Wallet;
import com.mavmavcat.domkredit.work.JobType;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Судимость: появляется вместе с приговором, отсчёт идёт с того дня, как вышел, потом гаснет сама. Пока она есть, её видят
 * работодатели, консульство, миграционная служба и избирком; снять раньше можно в участке — после половины срока и без новых дел.
 */
public final class Convict {
    private static final long DAY = 24000L;
    public static final int FEE = 320;

    private Convict() {
    }

    /** Суд вынес приговор: судимость прибавляется, старая — продлевается. */
    static void sentenced(ServerPlayer p, LawData.Record r, int[] v) {
        long days = switch (v[0]) {
            case Crime.FINE -> 2;
            case Crime.PROBATION -> 5;
            case Crime.JAIL -> 4;
            default -> Crime.weight(r.charge) >= 5.0 ? 10 : 7;
        };
        days = Math.round(days * Math.min(2.5, 1.0 + 0.5 * Math.max(0, r.convictions - 1)));
        long left = r.cleanAt > 0L ? Math.max(0L, r.cleanAt - LawService.now(p.level().getServer())) : r.cleanFor;
        r.cleanFor = Math.max(left, days * DAY);
        r.cleanAt = 0L;
        r.cleanAll = r.cleanFor;
        r.crime = r.charge;
        r.certUntil = 0L;
        ModChat.send(p, LawService.police("Судимость: " + r.charge + ". Погасится через " + days + " дн. после того, как всё отбудете. До тех пор её видят работодатели, консульство и избирком."));
        com.mavmavcat.domkredit.work.JobService.shame(p);
    }

    public static boolean active(ServerPlayer p) {
        LawData.Record r = LawData.get(p.level().getServer()).records.get(p.getUUID());
        return r != null && r.cleanFor > 0L;
    }

    /** Сколько ещё дней; 0 — судимости нет. */
    public static int days(ServerPlayer p) {
        MinecraftServer server = p.level().getServer();
        LawData.Record r = LawData.get(server).records.get(p.getUUID());
        if (r == null || r.cleanFor <= 0L) {
            return 0;
        }

        long left = r.cleanAt > 0L ? r.cleanAt - LawService.now(server) : r.cleanFor;
        return (int)Math.max(1L, (left + DAY - 1L) / DAY);
    }

    /** Раз в секунду: на воле срок идёт, под стражей и в розыске — стоит. */
    static void second(ServerPlayer p, LawData.Record r, long now) {
        if (r.cleanFor <= 0L) {
            if (r.convictions > 0) {
                // мир до 1.32: приговоры были, а срока у судимости не было
                r.cleanFor = r.cleanAll = 4L * DAY;
                r.cleanAt = 0L;
                r.crime = r.crime.isEmpty() ? "старое дело" : r.crime;
            }

            return;
        }

        boolean free = !r.jailed && r.wanted.isEmpty();
        if (!free) {
            if (r.cleanAt > 0L) {
                r.cleanFor = Math.max(20L, r.cleanAt - now);
                r.cleanAt = 0L;
            }
        } else if (r.cleanAt == 0L || r.cleanAt - now > r.cleanAll + DAY) {
            // вышел (или часы мира перевели назад)
            r.cleanAt = now + Math.min(r.cleanFor, r.cleanAll);
            LawData.get(p.level().getServer()).setDirty();
        } else if (now >= r.cleanAt) {
            wipe(p, r, "Судимость погашена: срок вышел. Для работодателей и консульства вы снова чистый лист.", "судимость погашена");
        }
    }

    private static void wipe(ServerPlayer p, LawData.Record r, String text, String note) {
        r.cleanFor = r.cleanAt = r.cleanAll = 0L;
        r.convictions = 0;
        r.crime = "";
        r.note(Custody.day(p.level().getServer()), note);
        Custody.dirty(p);
        ModChat.send(p, LawService.police(text));
        p.level().playSound(null, p.blockPosition(), net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP, net.minecraft.sounds.SoundSource.PLAYERS, 0.7F, 1.4F);
    }

    /** Хорошая характеристика с работы: за неё в участке делают скидку, а следователь — выводы. Пусто — нет. */
    static String praise(ServerPlayer p) {
        for (BankData.Work w : BankData.get(p.level().getServer()).work) {
            if (w.owner.equals(p.getUUID()) && w.rep >= 65) {
                return JobType.byId(w.job).employer;
            }
        }

        return "";
    }

    static int fee(ServerPlayer p) {
        return praise(p).isEmpty() ? FEE : FEE / 2;
    }

    /** null — можно снимать досрочно; текст — почему нет. */
    static String early(ServerPlayer p, LawData.Record r, long now) {
        if (r.cleanFor <= 0L) {
            return "Судимости за вами нет.";
        } else if (r.jailed || !r.wanted.isEmpty() || BankData.get(p.level().getServer()).fines(p.getUUID()) > 0) {
            return "Сначала закройте розыск и штрафы.";
        } else if (r.cleanAt == 0L || r.cleanAt - now > r.cleanAll / 2L) {
            return "Рано: должна пройти половина срока. Осталось до неё " + Math.max(1L, (r.cleanAt - now - r.cleanAll / 2L + DAY - 1L) / DAY) + " дн.";
        }

        return null;
    }

    static String remove(ServerPlayer p, LawData.Record r, long now) {
        String no = early(p, r, now);
        if (no != null) {
            return no;
        }

        String lack = Wallet.pay(p, fee(p), "ходатайство о снятии судимости");
        if (lack != null) {
            return lack;
        }

        wipe(p, r, "Суд снял судимость досрочно. Постарайтесь, чтобы следующая не появилась.", "судимость снята досрочно");
        return "Ходатайство удовлетворили по телефону: судья сегодня добрый. Живите чисто.";
    }

    public static String debug(ServerPlayer p) {
        LawData.Record r = Custody.rec(p);
        return "судимость " + r.cleanFor + "/" + r.cleanAll + ", погасится " + r.cleanAt + ", приговоров " + r.convictions + ", дней " + days(p);
    }

    public static void debugSet(ServerPlayer p, long ticks) {
        LawData.Record r = Custody.rec(p);
        r.convictions = Math.max(1, r.convictions);
        r.cleanFor = r.cleanAll = ticks;
        r.cleanAt = 0L;
        r.crime = Crime.THEFT;
    }
}

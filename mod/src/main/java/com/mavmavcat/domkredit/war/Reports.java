package com.mavmavcat.domkredit.war;

import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.rail.Messenger;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.server.MinecraftServer;

/**
 * Что пишут каналы о прилётах: сперва перепуганные очевидцы, потом «Монитор неба» с фактами, после отбоя — городские службы с цифрами,
 * а утром — сводка за сутки. Цифры настоящие: сколько окон выбило и что задето, считает сам взрыв.
 */
final class Reports {
    private record Later(long at, int channel, String text, boolean loud) {
    }

    private static final List<Later> LATER = new ArrayList<>();
    /** Куда попало за эту тревогу: у нас, у них. */
    private static final List<List<String>> PLACES = List.of(new ArrayList<>(), new ArrayList<>());
    private static final int[] PANES = new int[2];
    private static final int[] FALLEN = new int[2];

    // {w} — место (и в падежах: {w:р} — у чего, {w:т} — над чем), {k} — чем ударило
    private static final String[] EYE = {
        "АААА рвануло возле {w:р}!!! Все живы??", "{w}: прилёт. Стёкол нет НИ У КОГО. Кота нашли, кот в шоке", "Слышали?! У меня люстра упала. Это где-то у {w:р}", "Чёрный дым над {w:т}, пожарные едут, дорогу дайте!!",
        "Я на балконе был, вспышка — и меня на диван занесло. {w}, если что", "{w}: горит, снимать не буду, и вы не снимайте", "Ребята, кто сейчас у {w:р}, отзовитесь в комментариях", "Прилетело. {w}. Сигналки орут у всех машин сразу, красиво и страшно",
        "Дом подпрыгнул. Честное слово. {w}", "{w}: бабахнуло так, что борщ сам себя посолил штукатуркой", "Кто у {w:р} — не стойте у окон, бывает и второй раз!", "Это не гром, это {w}. Мама, я в порядке"
    };
    private static final String[] EYE_S = {
        "Mein Gott, {w}! Окна вылетели вместе с геранью!", "{w}: удар. Соседи в пижамах, но построились по росту", "Взрыв у {w:р}. Полка с фарфором… была полка с фарфором", "Над {w:т} дым. Пожарные приехали за две минуты, как в инструкции",
        "Часы у {w:р} остановились ровно в момент удара. Символично и дорого", "{w}: весь тротуар в стекле. Дворник уже метёт. Ночью. Герой", "Кто живёт у {w:р} — напишите, что целы!", "У нас с потолка упала штукатурка на штрудель. {w}, держитесь"
    };
    private static final String[] FACT = {
        "💥 Попадание: {w}. Предварительно: {k}. Держитесь подальше: возможен повторный удар.", "💥 {w}: взрыв. По звуку: {k}. Службы выехали.", "💥 Есть прилёт. {w}. Тип: {k}. Отбоя ещё нет, не подходите смотреть.",
        "💥 Минус тишина. {w}. Что это было: {k}."
    };
    private static final String[] SHOT = {
        "✅ {k}: минус. Над {w:т} сыплются обломки, не подбирайте.", "✅ Сбили! Цель ({k}) не дошла до {w:р}.", "✅ Хлопок в небе над {w:т} — это наши отработали. {k}, до свидания.", "✅ Есть перехват: {k}. {w}."
    };
    private static final String[] DUD = {
        "🎈 {w}: упал муляж. Фанера, моторчик и пенопласт. ПВО потратило нервы, мы тоже.", "🎈 Ложная цель: у {w:р} лежит пустышка без заряда. Это отвлекали от настоящих.", "🎈 «Грозный дрон» у {w:р} оказался имитатором. Дети уже просят крылья."
    };
    private static final String[] UXO = {
        "🧨 {w}: {k} не разорвалась. Сапёры оцепили место, работают тихо и вежливо.", "🧨 Повезло: {k} воткнулась у {w:р} и молчит. Не трогайте, не нюхайте, не фотографируйтесь."
    };
    private static final String[] FELL = {
        "🔥 Обломки сбитой цели упали: {w}. Небольшой пожар, тушат.", "🔥 {w}: с неба прилетел горящий кусок железа. Спасибо, что не целиком.", "🔥 Осколки сбитой цели: {w}. Подбирать на сувениры запрещено, остыть не успели."
    };
    private static final String[] CLEAN = {
        "Коммунальщики уже на местах: метут стекло, закрывают окна фанерой. Пункт обогрева и чая открыт.", "Пострадавшим помогают на месте. Аварийные бригады работают без перерыва.", "Спасатели разобрали завалы, все отозвались. Восстановление начнётся после отбоя.",
        "Кому выбило окна — заявку подавать не нужно, бригады обходят дома сами."
    };

    private Reports() {
    }

    static void reset() {
        LATER.clear();
        for (int s = 0; s < 2; s++) {
            PLACES.get(s).clear();
            PANES[s] = 0;
            FALLEN[s] = 0;
        }
    }

    static void later(MinecraftServer server, long ticks, int channel, String text, boolean loud) {
        LATER.add(new Later(server.overworld().getGameTime() + ticks, channel, text, loud));
    }

    static void tick(MinecraftServer server, long now) {
        for (int i = 0; i < LATER.size(); i++) {
            Later l = LATER.get(i);
            // часы мира могли перевести назад — не ждём вечно
            if (now >= l.at || l.at - now > 24000L) {
                LATER.remove(i--);
                if (l.loud) {
                    Messenger.post(server, l.channel, l.text, true);
                } else {
                    Messenger.quiet(server, l.channel, l.text);
                }
            }
        }
    }

    private static Random rng(MinecraftServer server, int salt) {
        return new Random(server.overworld().getGameTime() * 31L + salt * 7919L + LATER.size());
    }

    private static String pick(Random rng, String[] l, Kind k, String where) {
        return Cases.fill(l[rng.nextInt(l.length)].replace("{k}", k.title.toLowerCase(java.util.Locale.ROOT).replace("«оса»", "«Оса»").replace("«кречет»", "«Кречет»").replace("«гром»", "«Гром»").replace("«горох»", "«Горох»")), where);
    }

    /** Место коротко: без «дорога, район «…»» по два раза. */
    private static String place(Targets.Target t) {
        return t.foreign() && !t.where().contains("«") && !t.where().contains("площадь") && !t.where().contains(WarService.foreign()) ? t.where() + " (" + WarService.foreign() + ")" : t.where();
    }

    private static boolean near(MinecraftServer server, Targets.Target t, double r) {
        return Targets.near(Targets.watchers(server, t.foreign()), t.x(), t.z()) < r;
    }

    /** Попадание: очевидцы — сразу, факты — через полминуты. */
    static void hit(MinecraftServer server, WarData d, Kind k, Targets.Target t, Scar scar) {
        int s = t.foreign() ? 1 : 0;
        Random rng = rng(server, t.x());
        String w = place(t);
        if (rng.nextInt(100) < 75) {
            later(server, 30L + rng.nextInt(120), s == 1 && rng.nextInt(2) == 0 ? Messenger.NEIGHBOR : s == 0 && rng.nextInt(3) == 0 ? 1 : Messenger.PANIC, pick(rng, s == 1 ? EYE_S : EYE, k, w), false);
        }

        later(server, 60L + rng.nextInt(200), Messenger.SKY, (s == 1 ? WarService.foreign() + ". " : "") + pick(rng, FACT, k, w), near(server, t, 160.0));
        PLACES.get(s).add(w);
        PANES[s] += scar.panes;
    }

    static void shot(MinecraftServer server, WarData d, Kind k, Targets.Target t) {
        if (t == null) {
            return;
        }

        Random rng = rng(server, t.z());
        if (rng.nextInt(100) < 60) {
            later(server, 20L + rng.nextInt(60), Messenger.SKY, pick(rng, SHOT, k, Targets.place(server, t.x(), t.z())), false);
        }
    }

    static void dud(MinecraftServer server, WarData d, Kind k, Targets.Target t) {
        Random rng = rng(server, t.x() + t.z());
        later(server, 80L + rng.nextInt(160), Messenger.SKY, pick(rng, k == Kind.SHAHED || k == Kind.JET ? DUD : UXO, k, place(t)), near(server, t, 120.0));
    }

    static void fell(MinecraftServer server, WarData d, Targets.Target t) {
        FALLEN[t.foreign() ? 1 : 0]++;
        Random rng = rng(server, t.x() - t.z());
        if (rng.nextInt(100) < 45) {
            later(server, 60L + rng.nextInt(140), Messenger.SKY, pick(rng, FELL, Kind.DEBRIS, t.where()), false);
        }
    }

    /** Отбой: городские службы подводят итог с настоящими цифрами. */
    static void after(MinecraftServer server, WarData d, int s, int hits) {
        List<String> l = PLACES.get(s);
        Random rng = rng(server, s * 31 + hits);
        // то, что допишут уже после отбоя, не должно звать в укрытие
        LATER.replaceAll(q -> new Later(q.at, q.channel, q.text.replace(" Отбоя ещё нет, не подходите смотреть.", " Место оцеплено.").replace(" Держитесь подальше: возможен повторный удар.", " Место оцеплено."), q.loud));
        if (!l.isEmpty()) {
            StringBuilder b = new StringBuilder("🏛 ").append(s == 0 ? WarService.HOME : WarService.foreign()).append(", последствия атаки. Попаданий: ").append(l.size()).append(" — ");
            for (int i = 0; i < Math.min(4, l.size()); i++) {
                b.append(i == 0 ? "" : "; ").append(l.get(i));
            }

            b.append(l.size() > 4 ? " и ещё " + (l.size() - 4) + "." : ".");
            if (PANES[s] > 0) {
                b.append(" Выбито окон: ").append(PANES[s]).append('.');
            }

            if (FALLEN[s] > 0) {
                b.append(" Мест падения обломков: ").append(FALLEN[s]).append('.');
            }

            later(server, 300L + rng.nextInt(300), Messenger.OFFICIAL, b.append(' ').append(CLEAN[rng.nextInt(CLEAN.length)]).toString(), l.size() > 2);
        }

        l.clear();
        PANES[s] = 0;
        FALLEN[s] = 0;
    }

    /** Утренняя сводка за прошедшие сутки. */
    static void digest(MinecraftServer server, WarData d, int mode) {
        int[] t = d.today;
        long n = d.day - d.startedAt / 24000L;
        if (n >= 1L && t[0] + t[1] > 0) {
            Messenger.post(
                server, Messenger.OFFICIAL,
                "📋 Сводка, день войны " + n + ". " + Rhythm.title(mode) + ". " + WarService.HOME + ": тревог " + t[0] + ", сбито " + t[2] + ", попаданий " + t[4] + ". " + WarService.foreign() + ": тревог " + t[1] + ", сбито " + t[3] + ", попаданий " + t[5]
                    + ". " + WarEconomy.line(server, d),
                true
            );
        } else if (n >= 1L) {
            Messenger.post(server, Messenger.OFFICIAL, "📋 Сводка, день войны " + n + ". Ни одной тревоги за сутки. Радоваться боимся.", true);
        }

        java.util.Arrays.fill(t, 0);
        d.setDirty();
    }

    /** Автотест: все заготовки постов, по одному с подстановкой. */
    static List<String> debugAll() {
        List<String> out = new ArrayList<>();
        int i = 0;
        for (String[] l : new String[][]{EYE, EYE_S, FACT, SHOT, DUD, UXO, FELL}) {
            for (String t : l) {
                out.add(pick(new Random(i), new String[]{t}, Kind.of(i % 6), i % 2 == 0 ? "дорога, район «Центр»" : "вход в метро «Парк»"));
                i++;
            }
        }

        return out;
    }
}

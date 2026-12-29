package com.mavmavcat.domkredit.law;

import java.util.Locale;

/** Статьи: насколько тяжело, что говорит следователь и сколько за это дают. */
public final class Crime {
    public static final String UNPAID = "неуплата штрафа";
    public static final String TRESPASS = "незаконное проникновение в чужой дом";
    public static final String AGAIN = "повторное проникновение в чужой дом";
    public static final String BREAKING = "порча чужого дома";
    public static final String BANK = "порча имущества банка";
    public static final String CITY = "порча городского имущества";
    public static final String THEFT = "кража из чужого дома";
    public static final String ASSAULT = "нападение на жильца";
    public static final String COP = "нападение на полицейского";
    public static final String ARSON = "поджог чужого дома";
    public static final String BLAST = "подрыв чужого дома";
    public static final String ESCAPE = "побег из колонии";
    public static final String MURDER = "убийство жителя";
    public static final String KIDNAP = "похищение жителя";
    public static final String LOOT = "мародёрство во время тревоги";
    public static final String WEAPON = "угроза оружием";
    public static final String PET = "жестокость к животным";
    public static final String LAVA = "лава среди домов";
    public static final String STREET = "взрыв среди домов";
    /** Приговоры. */
    public static final int FREE = 0;
    public static final int FINE = 1;
    public static final int PROBATION = 2;
    public static final int JAIL = 3;
    public static final int COLONY = 4;
    /** Игровой час в тиках. */
    public static final long HOUR = 1000L;

    private Crime() {
    }

    public static double weight(String charge) {
        return switch (charge) {
            case UNPAID, TRESPASS -> 1.0;
            case AGAIN, CITY -> 2.0;
            case BREAKING, BANK, THEFT -> 3.0;
            case ASSAULT, COP -> 4.0;
            case ARSON -> 5.0;
            case BLAST -> 6.0;
            case MURDER -> 7.0;
            case STREET -> 5.0;
            case LAVA, LOOT -> 4.5;
            case KIDNAP -> 4.0;
            case WEAPON, PET -> 2.0;
            case ESCAPE -> 5.0;
            default -> 2.0;
        };
    }

    /** Все статьи по порядку: место в списке — бит в деле (Record.deeds). */
    static final String[] ALL = {UNPAID, TRESPASS, AGAIN, BREAKING, BANK, CITY, THEFT, ASSAULT, COP, ARSON, BLAST, ESCAPE, MURDER, KIDNAP, LOOT, WEAPON, PET, LAVA, STREET};

    static int bit(String charge) {
        for (int i = 0; i < ALL.length; i++) {
            if (ALL[i].equals(charge)) {
                return 1 << i;
            }
        }

        return 0;
    }

    /** Что в деле, от тяжёлого к лёгкому. Повторное проникновение включает первое. */
    static java.util.List<String> list(int set) {
        java.util.List<String> l = new java.util.ArrayList<>();
        for (int i = 0; i < ALL.length; i++) {
            if ((set & 1 << i) != 0 && !(ALL[i].equals(TRESPASS) && (set & bit(AGAIN)) != 0)) {
                l.add(ALL[i]);
            }
        }

        l.sort(java.util.Comparator.comparingDouble(c -> -weight(c)));
        return l;
    }

    /** Главная статья дела: под стражей — та, по которой задержан, на воле — та, по которой ищут. */
    static String main(LawData.Record r) {
        return r.jailed ? r.charge.isEmpty() ? r.wanted : r.charge : r.wanted.isEmpty() ? r.charge : r.wanted;
    }

    /** Остальные статьи, кроме главной. */
    static java.util.List<String> also(LawData.Record r) {
        java.util.List<String> l = list(r.deeds());
        l.remove(main(r));
        return l;
    }

    /** « А также: кража из чужого дома, порча чужого дома.» — или ничего. */
    static String more(LawData.Record r) {
        java.util.List<String> l = also(r);
        return l.isEmpty() ? "" : " А также: " + String.join(", ", l) + ".";
    }

    /** Прибавка за остальные статьи: каждая — четверть своей тяжести, всего не больше 2,4. */
    static double extra(LawData.Record r) {
        double s = 0.0;
        for (String c : also(r)) {
            s += weight(c) * 0.25;
        }

        return Math.min(2.4, s);
    }

    /** Как едут брать: 0 — мелочь, вежливо; 1 — обычный наряд; 2 — жёстко (две статьи, нападение, уже уходил); 3 — группа захвата. */
    static int danger(LawData.Record r) {
        String c = main(r);
        int n = 1 + also(r).size();
        double w = weight(c);
        if (n >= 3 || w >= 5.0 || n == 2 && w >= 4.0 || r.escapes >= 3) {
            return 3;
        }

        return n == 2 || w >= 4.0 || r.escapes > 0 ? 2 : petty(c) ? 0 : 1;
    }

    /** Дело могут отложить, если трижды ушёл от наряда: кроме долгов, побега, поджога, взрыва и дел из трёх статей. */
    static boolean drops(LawData.Record r) {
        String c = main(r);
        return !c.equals(UNPAID) && !c.equals(ESCAPE) && !c.equals(ARSON) && !c.equals(BLAST) && !c.equals(MURDER) && !c.equals(STREET) && also(r).size() < 2;
    }

    /** Мелочь: разбирают в участке, без суда. */
    public static boolean petty(String charge) {
        return weight(charge) <= 1.0;
    }

    /** Мелочь ли это дело целиком: со взрывчаткой в кармане и просроченный штраф — уже не мелочь. */
    public static boolean petty(LawData.Record r) {
        return petty(main(r)) && (r.found & Search.BLAST) == 0;
    }

    /** Прибавка за то, что нашли при обыске (ст. 263): огниво — только поджигателю, оружие — только драчуну. */
    static double carried(LawData.Record r) {
        return (r.found & Search.BLAST) != 0 ? 1.4
            : (r.found & Search.FIRE) != 0 && r.charge.equals(ARSON) || (r.found & Search.WEAPON) != 0 && (r.charge.equals(ASSAULT) || r.charge.equals(COP) || r.charge.equals(MURDER)) ? 0.6 : 0.0;
    }

    public static String article(String charge) {
        return switch (charge) {
            case UNPAID -> "ст. 20 «Долги надо отдавать»";
            case TRESPASS, AGAIN -> "ст. 162 «Чужой дом — не проходной двор»";
            case BREAKING, BANK, CITY -> "ст. 194 «Не ломай, что не строил»";
            case THEFT -> "ст. 185 «Положь на место»";
            case ASSAULT, COP -> "ст. 125 «Руки не распускать»";
            case ARSON -> "ст. 195 «Спички детям не игрушка»";
            case BLAST -> "ст. 261 «Динамит — не ключ от двери»";
            case ESCAPE -> "ст. 393 «Не досидел»";
            case MURDER -> "ст. 115 «Второй жизни не выдают»";
            case KIDNAP -> "ст. 146 «Человек не груз»";
            case LOOT -> "ст. 432 «Сирена — не распродажа»";
            case WEAPON -> "ст. 296 «Меч держи в ножнах»";
            case PET -> "ст. 299 «За кота ответишь»";
            case LAVA -> "ст. 239 «Лава — не ландшафтный дизайн»";
            case STREET -> "ст. 258 «Салют заказывали?»";
            default -> "ст. 173 «Нарушение порядка»";
        };
    }

    public static String proof(int evidence) {
        return switch (evidence) {
            case 0 -> "доказательств почти нет";
            case 1 -> "нечёткая запись с камеры";
            case 2 -> "запись с камеры и следы на месте";
            default -> "вас видели свидетели и сняла камера";
        };
    }

    /** О чём спросит следователь вторым вопросом. */
    public static String ask(String charge) {
        return switch (charge) {
            case UNPAID -> "Почему не заплатили вовремя?";
            case TRESPASS, AGAIN -> "Зачем вы вошли в чужой дом?";
            case BREAKING -> "Чем вам помешал этот дом?";
            case BANK -> "Дом принадлежит банку. Зачем вы его ломали?";
            case CITY -> "Что вам сделал город?";
            case THEFT -> "Что искали в чужих сундуках?";
            case ASSAULT -> "За что вы ударили человека?";
            case COP -> "Вы подняли руку на сотрудника. Объяснитесь.";
            case ARSON -> "Откуда взялся огонь?";
            case BLAST -> "Откуда у вас взрывчатка?";
            case ESCAPE -> "Чем вам не понравилось в колонии?";
            case MURDER -> "Человека больше нет. За что?";
            case KIDNAP -> "Куда вы везли жителя против его воли?";
            case LOOT -> "Люди бежали в подвал, а вы — в чужой шкаф. Зачем?";
            case WEAPON -> "Вас просили убрать оружие. Почему не убрали?";
            case PET -> "Что вам сделало животное?";
            case LAVA -> "Зачем вы вылили лаву среди домов?";
            case STREET -> "Что вы хотели взорвать?";
            default -> "Что скажете в своё оправдание?";
        };
    }

    public static String[] excuse(String charge) {
        return switch (charge) {
            case UNPAID -> new String[]{"Забыл, закрутился", "Дія зависла", "Копил на динамит"};
            case TRESPASS, AGAIN -> new String[]{"Ошибся дверью", "Меня пригласили", "Смотрел, как люди живут"};
            case BREAKING, BANK, CITY -> new String[]{"Не подумал, каюсь", "Оно само отвалилось", "Мне не понравился ремонт"};
            case THEFT -> new String[]{"Бес попутал", "Это моё, я узнал", "Проверял замки"};
            case ASSAULT, COP -> new String[]{"Погорячился, простите", "Он первый начал", "Рука соскользнула"};
            case ARSON -> new String[]{"Случайно вышло", "Меня там не было", "Было холодно"};
            case BLAST -> new String[]{"Ужасно сожалею", "Это был фейерверк", "Хотел сделать ремонт"};
            case MURDER -> new String[]{"Не знаю, что на меня нашло", "Он первый начал", "Это был несчастный случай"};
            case KIDNAP -> new String[]{"Хотел покатать, честно", "Он сам сел в лодку", "Это такси"};
            case LOOT -> new String[]{"Испугался и сглупил", "Спасал чужие вещи", "Думал, всё равно сгорит"};
            case WEAPON -> new String[]{"Растерялся, простите", "Это карнавальный", "Чистил на ходу"};
            case PET -> new String[]{"Мне самому стыдно", "Он на меня напал", "Перепутал с волком"};
            case LAVA -> new String[]{"Ведро выскользнуло", "Думал, это суп", "Обогревал улицу"};
            case STREET -> new String[]{"Не рассчитал, виноват", "Это был крот", "Проверял эхо"};
            case ESCAPE -> new String[]{"Соскучился по дому", "Ворота были открыты", "Каша была невкусная"};
            default -> new String[]{"Виноват", "Это не я", "Без причины"};
        };
    }

    /** Насколько строгим выйдет приговор: тяжесть статьи, прошлое и поведение. */
    public static double score(LawData.Record r, long now) {
        double s = weight(r.charge) + extra(r);
        s += Math.min(2.0, r.convictions * 0.7);
        s += r.probation > now ? 1.5 : 0.0;
        s += r.resisted > 0 ? 0.7 : 0.0;
        s += Math.min(1.0, r.lies * 0.4);
        s += r.bribe ? 0.6 : 0.0;
        s -= r.deal ? 0.7 : 0.0;
        s += carried(r);
        s -= r.confessed ? 0.8 : 0.0;
        s -= r.sorry ? 0.4 : 0.0;
        // просил на коленях: судья тоже человек, но не всегда мягкий
        s -= r.mercy > 1 ? 1.5 : r.mercy == 1 ? 0.8 : r.mercy < 0 ? -0.3 : 0.0;
        s -= r.damage > 0 && r.paid ? 0.8 : 0.0;
        s -= r.lawyer > 0 ? 0.9 : 0.0;
        // какой суд заказал стране парламент
        s += State.court();
        return s;
    }

    /** Приговор: {вид, размер} — штраф в кредо, камера в секундах, колония в часах. */
    public static int[] verdict(LawData.Record r, long now) {
        double s = score(r, now);
        if (r.evidence <= 0 && !r.confessed && !r.charge.equals(ESCAPE)) {
            return new int[]{FREE, 0};
        } else if (r.charge.equals(ESCAPE)) {
            return new int[]{COLONY, hours(s)};
        } else if (s < 1.9) {
            return new int[]{FINE, (int)Math.round(Math.max(1.0, s + 1.0) * 3.0) * 16};
        } else if (s < 2.9 && r.probation <= now) {
            return new int[]{PROBATION, 5};
        } else if (s < 4.2) {
            return new int[]{JAIL, Math.min(360, Math.max(60, (int)Math.round((s - 1.0) * 70.0 / 15.0) * 15))};
        } else {
            return new int[]{COLONY, hours(s)};
        }
    }

    private static int hours(double s) {
        return Math.max(12, Math.min(72, (int)Math.round((s - 2.6) * 8.0)));
    }

    public static String text(int[] v) {
        return switch (v[0]) {
            case FREE -> "оправдать за недоказанностью";
            case FINE -> "штраф " + v[1] + " ₭";
            case PROBATION -> "условный срок — " + v[1] + " дней";
            case JAIL -> "арест на " + v[1] / 60 + ":" + String.format(Locale.ROOT, "%02d", v[1] % 60) + " в камере участка";
            default -> hoursText(v[1]) + " колонии";
        };
    }

    public static String hoursText(long h) {
        long t = h % 10L;
        long c = h % 100L;
        return h + (t == 1L && c != 11L ? " час" : t >= 2L && t <= 4L && (c < 12L || c > 14L) ? " часа" : " часов");
    }

    public static String left(long ticks) {
        long m = Math.max(0L, ticks) * 60L / HOUR;
        return m / 60L + " ч " + String.format(Locale.ROOT, "%02d", m % 60L) + " мин";
    }
}

package com.mavmavcat.domkredit.war;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Названия мест в падежах, чтобы сводки читались по-человечески: «у Почтовой улицы», «над кемпингом «Лесная поляна»», «дом на Главной улице, 7».
 * Склоняется всё до кавычек, номера и предлога; само название в кавычках не трогаем.
 */
public final class Cases {
    /** Слова, которые меняются не по общему правилу: родительный, творительный, предложный, винительный. */
    private static final Map<String, String[]> ODD = Map.ofEntries(
        Map.entry("посёлок", new String[]{"посёлка", "посёлком", "посёлке", "посёлок"}), Map.entry("участок", new String[]{"участка", "участком", "участке", "участок"}),
        Map.entry("пустырь", new String[]{"пустыря", "пустырём", "пустыре", "пустырь"}), Map.entry("пути", new String[]{"путей", "путями", "путях", "пути"}),
        Map.entry("огороды", new String[]{"огородов", "огородами", "огородах", "огороды"}), Map.entry("цветы", new String[]{"цветов", "цветами", "цветах", "цветы"}),
        Map.entry("окрестности", new String[]{"окрестностей", "окрестностями", "окрестностях", "окрестности"}), Map.entry("родники", new String[]{"Родников", "Родниками", "Родниках", "Родники"}),
        Map.entry("церковь", new String[]{"церкви", "церковью", "церкви", "церковь"}), Map.entry("площадь", new String[]{"площади", "площадью", "площади", "площадь"}),
        Map.entry("вал", new String[]{"вала", "валом", "валу", "вал"}), Map.entry("берег", new String[]{"берега", "берегом", "берегу", "берег"})
    );
    /** Не склоняются. */
    private static final Set<String> STILL = Set.of("кафе", "айс-кафе", "депо", "депо-штрассе", "штадтверке", "штайнбау", "кпп", "мясо");
    /** С этих слов начинаются обычные, а не собственные названия: в середине фразы — с маленькой буквы. */
    private static final Set<String> COMMON = Set.of(
        "кемпинг", "смотровая", "карьер", "природная", "полиция", "аптека", "артель", "биржа", "вилла", "гостиница", "грузовой", "дом", "кафе", "айс-кафе", "кинотеатр", "книжная", "кондитерская", "лавка", "музей",
        "огороды", "озеро", "оптовый", "особняк", "пакгауз", "пекарня", "почта", "привокзальный", "ратуша", "река", "граница", "ресторан", "речной", "старое", "церковь", "школа", "автостоянка", "городская", "городской", "цветы"
    );

    private Cases() {
    }

    /** Имя места внутри фразы: «кемпинг «Сосновый бор»», но «Сосновка» и «Почтовая улица, 9». */
    public static String low(String name) {
        int i = name.indexOf(' ');
        String w = i < 0 ? name : name.substring(0, i);
        return COMMON.contains(w.toLowerCase(Locale.ROOT)) ? name.substring(0, 1).toLowerCase(Locale.ROOT) + name.substring(1) : name;
    }

    /** Падеж: «р» — у кого, «т» — над чем, «п» — на чём, «в» — во что. */
    public static String of(String name, char c) {
        if (name.startsWith("Мясо и рыба")) {
            return noun("лавка", c) + " «" + name + "»";
        }

        // адрес: не «у Почтовой улицы, 9», а «у дома на Почтовой улице, 9»
        int comma = name.lastIndexOf(", ");
        if (comma > 0 && comma + 2 < name.length() && Character.isDigit(name.charAt(comma + 2)) && !name.contains(" у ")) {
            return switch (c) {
                case 'р' -> "дома на ";
                case 'т' -> "домом на ";
                case 'п' -> "доме на ";
                default -> "дом на ";
            } + words(name.substring(0, comma), 'п') + name.substring(comma);
        }

        int end = name.length();
        for (String stop : new String[]{"«", ",", "(", "№", " у ", " в ", " на ", " до ", " · "}) {
            int k = name.indexOf(stop);
            if (k >= 0) {
                end = Math.min(end, k);
            }
        }

        String head = name.substring(0, end);
        String core = head.stripTrailing();
        return core.isEmpty() ? name : words(core, c) + head.substring(core.length()) + name.substring(end);
    }

    private static String words(String s, char c) {
        String[] w = s.split(" ");
        boolean noun = false;
        for (int i = 0; i < w.length; i++) {
            boolean adj = adjective(w[i]);
            if (noun && !(adj && i == 1 && w.length == 2)) {
                // после главного слова — уже дополнение: «биржа труда»
                break;
            }

            if (adj) {
                w[i] = adj(w[i], c, i + 1 < w.length ? w[i + 1] : "");
            } else {
                w[i] = noun(w[i], c);
                noun = true;
            }
        }

        return String.join(" ", w);
    }

    private static boolean adjective(String w) {
        String l = w.toLowerCase(Locale.ROOT);
        return l.length() > 4 && (l.endsWith("ая") || l.endsWith("ое") || l.endsWith("ый") || l.endsWith("ий") || l.endsWith("ой"));
    }

    private static String adj(String w, char c, String next) {
        String stem = w.substring(0, w.length() - 2);
        char z = Character.toLowerCase(stem.charAt(stem.length() - 1));
        if (w.endsWith("ая")) {
            return stem + (c == 'в' ? "ую" : "жшщч".indexOf(z) >= 0 ? "ей" : "ой");
        } else if (c == 'в') {
            return w;
        }

        boolean soft = w.endsWith("ий") && "гкх".indexOf(z) < 0;
        return stem + switch (c) {
            case 'р' -> soft ? "его" : "ого";
            case 'т' -> soft || "гкх".indexOf(z) >= 0 ? "им" : "ым";
            default -> soft ? "ем" : "ом";
        };
    }

    private static String noun(String w, char c) {
        String l = w.toLowerCase(Locale.ROOT);
        String[] odd = ODD.get(l);
        int k = "ртпв".indexOf(c);
        if (odd != null) {
            return Character.isUpperCase(w.charAt(0)) ? odd[k].substring(0, 1).toUpperCase(Locale.ROOT) + odd[k].substring(1) : odd[k];
        } else if (STILL.contains(l) || w.length() < 3 || w.equals(w.toUpperCase(Locale.ROOT))) {
            return w;
        }

        String stem = w.substring(0, w.length() - 1);
        char last = l.charAt(l.length() - 1);
        char z = l.charAt(l.length() - 2);
        return switch (last) {
            case 'а' -> stem + new String[]{"гкхжшчщ".indexOf(z) >= 0 ? "и" : "ы", "жшчщц".indexOf(z) >= 0 ? "ей" : "ой", "е", "у"}[k];
            case 'я' -> stem + new String[]{"и", "ей", z == 'и' ? "и" : "е", "ю"}[k];
            case 'о' -> stem + new String[]{"а", "ом", "е", "о"}[k];
            case 'е' -> z == 'ь' || z == 'и' ? stem + new String[]{"я", "ем", "е", "е"}[k] : z == 'щ' ? stem + new String[]{"а", "ем", "е", "е"}[k] : w;
            case 'ь' -> stem + new String[]{"и", "ью", "и", "ь"}[k];
            case 'й' -> stem + new String[]{"я", "ем", "е", "й"}[k];
            case 'ы', 'и', 'у', 'ю', 'э' -> w;
            default -> w + new String[]{"а", "ом", "е", ""}[k];
        };
    }

    /** Подставляет место в заготовку: {w} — как есть, {w:р}, {w:т}, {w:п}, {w:в} — в падеже; фразы начинаются с большой буквы. */
    static String fill(String text, String place) {
        String where = low(place);
        String t = text.replace("{w}", where);
        for (char c : new char[]{'р', 'т', 'п', 'в'}) {
            t = t.contains("{w:" + c + "}") ? t.replace("{w:" + c + "}", of(where, c)) : t;
        }

        // «у дороги у Сосновки» → «на дороге у Сосновки»
        for (String[] r : new String[][]{{"у улицы у ", "на улице у "}, {"у дороги у ", "на дороге у "}, {"у дороги, район", "на дороге, район"}, {"возле улицы у ", "на улице у "}, {"возле дороги у ", "на дороге у "}, {"возле дороги, район", "на дороге, район"}}) {
            t = t.startsWith(r[0]) ? r[1] + t.substring(r[0].length()) : t.replace(" " + r[0], " " + r[1]);
        }

        return start(t);
    }

    /** Большая буква в начале каждого предложения. */
    static String start(String t) {
        StringBuilder b = new StringBuilder(t);
        boolean up = true;
        for (int i = 0; i < b.length(); i++) {
            char c = b.charAt(i);
            if (Character.isLetter(c)) {
                if (up) {
                    b.setCharAt(i, Character.toUpperCase(c));
                }

                up = false;
            } else if (Character.isDigit(c)) {
                up = false;
            } else if ((c == '.' || c == '!' || c == '?') && i + 1 < b.length() && b.charAt(i + 1) == ' ') {
                up = true;
            }
        }

        return b.toString();
    }
}

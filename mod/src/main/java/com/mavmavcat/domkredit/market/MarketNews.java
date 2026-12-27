package com.mavmavcat.domkredit.market;

import java.util.function.Function;
import java.util.random.RandomGenerator;

public final class MarketNews {
    private static final MarketNews.T[] GOOD = new MarketNews.T[]{
        t("Банк", "Изумрудный банк добавил %s в свои резервы"),
        t("Киты", "Житель-миллиардер скупает %s на все изумруды"),
        t("Биржа", "%s выходит на биржу Незера"),
        t("Мир", "Криперы признали %s надёжной монетой"),
        t("Дія", "Дія начала принимать штрафы в %s"),
        t("Киты", "Кит купил огромный пакет %s"),
        t("Бизнес", "«Смачна доставка» принимает оплату в %s"),
        t("Технологии", "Разработчики %s выпустили обновление 2.0"),
        t("Мир", "Библиотекари деревни хранят сбережения в %s"),
        t("Мир", "Эндермены перенесли свои кошельки в %s"),
        t("Бизнес", "Агентство «Ключ» продаёт дома за %s"),
        t("Бизнес", "Торговая гильдия выбрала %s для расчётов"),
        t("Технологии", "%s прошёл аудит безопасности без замечаний"),
        t("Мир", "Пиглины меняют золото на %s"),
        t("Бизнес", "Фермеры «Колоска» получают зарплату в %s"),
        t("Технологии", "Майнинг %s стал вдвое дешевле"),
        t("Мир", "Визер заявил: «Беру %s на все три головы»"),
        t("Банк", "Коллекторы банка тайно копят %s"),
        t("Бизнес", "Лесопилка «Дубок» платит премии в %s"),
        t("Бизнес", "«Швидка Пошта» запустила доставку за %s"),
        t("Мемы", "Аксолотли-блогеры хвалят %s в своих роликах"),
        t("Аналитика", "Эксперты называют %s «цифровым алмазом»"),
        t("Дія", "Инспектор Дії признался, что держит %s"),
        t("Биржа", "%s попал в индекс «Топ-10 кубических монет»"),
        t("Технологии", "Сеть %s ускорилась в 10 раз после обновления"),
        t("Мир", "Деревенский маяк теперь работает на %s"),
        t("Биржа", "Фьючерсы на %s побили рекорд по объёму"),
        t("Бизнес", "ЧОП «Щит» охраняет хранилища %s")
    };
    private static final MarketNews.T[] BAD = new MarketNews.T[]{
        t("Хакеры", "Слух: эндермены взломали кошелёк %s"),
        t("Киты", "Кит слил крупный пакет %s"),
        t("Банк", "Коллекторы требуют погасить долги в %s"),
        t("Регулятор", "Регулятор Дії начал проверку %s"),
        t("Мир", "Крипер взорвал майнинг-ферму %s"),
        t("Технологии", "Разработчики %s ушли в Энд и не отвечают"),
        t("Биржа", "Биржа Незера исключила %s из списка"),
        t("Технологии", "В коде %s нашли баг: монеты утекают в лаву"),
        t("Скандал", "Скандал: основатель %s оказался зомби"),
        t("Хакеры", "Фантомы атаковали сервера %s"),
        t("Технологии", "Транзакции %s идут по три дня — жители в ярости"),
        t("Мир", "Иссушитель разрушил хранилище %s"),
        t("Банк", "Банк предупредил: %s — высокорисковый актив"),
        t("Мемы", "Паника: кто-то продаёт %s за гнилую плоть"),
        t("Скандал", "Утечка: треть всех %s принадлежит одной ведьме"),
        t("Регулятор", "%s не прошёл проверку Дії: штраф 16 000 кредо"),
        t("Мир", "Пиглины отказались принимать %s"),
        t("Технологии", "Сеть %s зависла после грозы"),
        t("Хакеры", "Мошенники выпустили поддельный %s"),
        t("Скандал", "Команда %s тайно продала свои монеты"),
        t("Регулятор", "Стражи деревни запретили %s на рынке"),
        t("Аналитика", "Эксперты: пузырь %s скоро лопнет"),
        t("Мир", "Шахту %s затопило — майнеры бастуют"),
        t("Хакеры", "Скелеты-хакеры украли ключи %s"),
        t("Биржа", "Массовые ликвидации лонгов по %s"),
        t("Скандал", "Инфлюенсер-свинья признался, что рекламировал %s за морковку")
    };
    private static final MarketNews.T[] NEUTRAL = new MarketNews.T[]{
        t("Мир", "Житель спросил у библиотекаря, что такое блокчейн"),
        t("Биржа", "БанкоБит обновил дизайн приложения"),
        t("Опрос", "Опрос: 60%% жителей не знают, что такое %s"),
        t("Мир", "В деревне прошла криптоконференция — пришли два жителя и кот"),
        t("Мир", "Торговцы спорят, что надёжнее: %s или изумруды в сундуке"),
        t("Бизнес", "Курьер «Смачной доставки» получил чаевые в %s"),
        t("Мемы", "Мем дня: крипер-трейдер с плечом ×100"),
        t("Аналитика", "Аналитики разошлись во мнениях о %s"),
        t("Биржа", "Объём торгов %s сегодня в пределах нормы"),
        t("Биржа", "БанкоБит напоминает: не торгуйте последними алмазами"),
        t("Мир", "Жители деревни учатся рисовать свечные графики"),
        t("Мемы", "Слизень купил %s и подпрыгнул от радости"),
        t("Биржа", "Техработы на бирже прошли без сбоев"),
        t("Мир", "Бабушка-жительница хранит %s под кроватью")
    };
    private static final MarketNews.T[] MARKET_GOOD = new MarketNews.T[]{
        t("Рынок", "Бычий рынок: жители массово покупают крипту"),
        t("Рынок", "Изумрудный банк снизил ставки — рынок растёт"),
        t("Рынок", "Приток новых трейдеров из соседней деревни"),
        t("Рынок", "«Криптозима закончилась!» — рынок зеленеет"),
        t("Рынок", "Торговцы-жители начали принимать крипту повсеместно")
    };
    private static final MarketNews.T[] MARKET_BAD = new MarketNews.T[]{
        t("Рынок", "Паника на рынке: все бегут в алмазы"),
        t("Рынок", "Изумрудный банк повысил ставки"),
        t("Рынок", "Обвал: криперы взорвали дата-центр биржи"),
        t("Рынок", "Регулятор Дії ужесточает правила для крипты"),
        t("Рынок", "Медвежий рынок: трейдеры фиксируют убытки")
    };
    private static final String[] ANALYST_UP = new String[]{
        "Аналитики ждут роста %s", "Трейдеры массово открывают лонги по %s", "Технический анализ: у %s пробой вверх", "Киты накапливают %s"
    };
    private static final String[] ANALYST_DOWN = new String[]{
        "Аналитики ждут коррекции %s", "Шорты по %s на рекордном уровне", "Технический анализ: %s пробил поддержку", "Киты выводят %s с кошельков"
    };
    private static final String[] RUMOR = new String[]{
        "Слух: скоро большой партнёр у %s",
        "Слух: %s могут исключить с биржи",
        "Говорят, в %s вложился сам Изумрудный банк",
        "Инсайдер: у %s проблемы с ликвидностью"
    };
    public static final int INTERVAL_MIN = 30;
    public static final int INTERVAL_MAX = 80;

    private MarketNews() {
    }

    private static MarketNews.T t(String category, String text) {
        return new MarketNews.T(category, text);
    }

    private static String fmt(String pattern, Coin c) {
        return String.format(pattern, c.ticker);
    }

    private static Coin pick(RandomGenerator r, boolean allowStable) {
        Coin[] all = Coin.values();

        for (int i = 0; i < 8; i++) {
            Coin c = all[r.nextInt(all.length)];
            if (allowStable || !c.stable()) {
                return c;
            }
        }

        return Coin.BALM;
    }

    public static MarketNews.News random(Function<Coin, double[]> state, RandomGenerator r, long sec) {
        double roll = r.nextDouble();
        if (roll < 0.52) {
            Coin c = pick(r, false);
            boolean up = r.nextBoolean();
            double size = (0.25 + r.nextDouble() * 0.55) * c.hourVol;
            double log = up ? size : -size;
            PriceModel.news(state.apply(c), log, 0.03 + r.nextDouble() * 0.04, 0.25 + r.nextDouble() * 0.4);
            MarketNews.T t = (up ? GOOD : BAD)[r.nextInt((up ? GOOD : BAD).length)];
            return new MarketNews.News(sec, c.ticker, t.category(), fmt(t.text(), c), Math.expm1(log) * 100.0);
        }

        if (roll < 0.6) {
            boolean up = r.nextBoolean();
            double size = 0.015 + r.nextDouble() * 0.035;

            for (Coin c : Coin.values()) {
                if (!c.stable()) {
                    PriceModel.news(state.apply(c), (up ? size : -size) * c.beta * (0.7 + r.nextDouble() * 0.6), 0.04, 0.5);
                }
            }

            MarketNews.T t = (up ? MARKET_GOOD : MARKET_BAD)[r.nextInt((up ? MARKET_GOOD : MARKET_BAD).length)];
            return new MarketNews.News(sec, "", t.category(), t.text(), Math.expm1(up ? size : -size) * 100.0);
        } else if (!(roll < 0.76)) {
            if (roll < 0.88) {
                Coin c = pick(r, false);
                boolean up = r.nextBoolean();
                double size = (0.2 + r.nextDouble() * 0.3) * c.hourVol;
                PriceModel.news(state.apply(c), up ? size : -size, 0.05, 0.15);
                String text = up ? RUMOR[r.nextInt(2) * 2] : RUMOR[1 + r.nextInt(2) * 2];
                return new MarketNews.News(sec, c.ticker, "Слухи", fmt(text, c), Math.expm1(up ? size : -size) * 100.0);
            } else {
                Coin c = pick(r, true);
                MarketNews.T t = NEUTRAL[r.nextInt(NEUTRAL.length)];
                return new MarketNews.News(sec, t.text().contains("%s") ? c.ticker : "", t.category(), fmt(t.text(), c), 0.0);
            }
        } else {
            Coin c = pick(r, false);
            int regime = (int)state.apply(c)[10];
            boolean up = regime != 0 && r.nextDouble() < 0.72 ? regime > 0 : r.nextBoolean();
            String[] pool = up ? ANALYST_UP : ANALYST_DOWN;
            return new MarketNews.News(sec, c.ticker, "Аналитика", fmt(pool[r.nextInt(pool.length)], c), 0.0);
        }
    }

    public static int mood(MarketNews.News n) {
        if (n.effect() > 0.001) {
            return 1;
        }

        if (n.effect() < -0.001) {
            return -1;
        }

        for (String p : ANALYST_UP) {
            if (matches(n.text(), p)) {
                return 1;
            }
        }

        for (String p : ANALYST_DOWN) {
            if (matches(n.text(), p)) {
                return -1;
            }
        }

        return 0;
    }

    private static boolean matches(String text, String pattern) {
        for (String part : pattern.split("%s", -1)) {
            if (!part.isEmpty() && !text.contains(part)) {
                return false;
            }
        }

        return true;
    }

    public static MarketNews.News jump(Coin c, double log, long sec) {
        String text = log > 0.0 ? "ПАМП! Киты разгоняют " + c.ticker : "ДАМП! Киты сбрасывают " + c.ticker;
        return new MarketNews.News(sec, c.ticker, "Киты", text, Math.expm1(log) * 100.0);
    }

    public record News(long sec, String coin, String category, String text, double effect) {
    }

    private record T(String category, String text) {
    }
}

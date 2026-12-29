package com.mavmavcat.domkredit.law;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.ChatFormatting;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;

/**
 * Кодекс Кредитограда: статьи, наказания и права. Наказания не выдуманы, а посчитаны тем же приговором, что и в суде,
 * поэтому книга, телефон и судья всегда говорят одно и то же.
 */
public final class Code {
    /** Статья: номер, название, за что, по какому делу считать наказание (пусто — наказание написано словами). */
    public record Article(int number, String title, String text, String charge, String words) {
        /** Что за это бывает. */
        public String punish() {
            return this.charge.isEmpty() ? this.words : range(this.charge) + (this.words.isEmpty() ? "" : " " + this.words);
        }
    }

    public static final List<Article> ARTICLES = List.of(
        new Article(20, "Долги надо отдавать", "Штраф не оплачен за три дня.", "", "Оплатить на допросе — и домой. Или арест вместо штрафа: после него долг списан."),
        new Article(125, "Руки не распускать", "Нападение на жителя, прохожего или на полицейского.", Crime.ASSAULT, ""),
        new Article(162, "Чужой дом — не проходной двор", "Вошёл без спроса: сперва предупреждение, потом штраф, потом наряд. Второй раз — уже суд.", Crime.AGAIN, ""),
        new Article(185, "Положь на место", "Кража из чужого дома — и в городе, и в деревне.", Crime.THEFT, ""),
        new Article(194, "Не ломай, что не строил", "Порча чужого дома или имущества банка. Банк под сигнализацией: второй блок — и наряд едет.", Crime.BREAKING, "И ущерб — по 4 ₭ за блок."),
        new Article(195, "Спички детям не игрушка", "Поджог любого чужого дома: из каталога, городского, деревенского. Увидит полиция — возьмут на месте, увидят люди — опознают, никто не увидит — найдут по следам. Не всегда.", Crime.ARSON, ""),
        new Article(261, "Динамит — не ключ от двери", "Подрыв чужого дома.", Crime.BLAST, ""),
        new Article(115, "Второй жизни не выдают", "Убийство жителя. Свидетель не нужен: следствие находит почти всегда.", Crime.MURDER, ""),
        new Article(146, "Человек не груз", "Посадил жителя в лодку или вагонетку и везёшь. Полминуты он терпит, потом это похищение.", Crime.KIDNAP, ""),
        new Article(173, "Тишина после десяти", "Блок нот, колокол, рог или салют ночью под чужими окнами. Первый раз — попросят.", "", "Штраф 24 ₭."),
        new Article(188, "Огород не твой", "Собрал чужой урожай в деревне на глазах у хозяев.", "", "Штраф 32 ₭."),
        new Article(239, "Лава — не ландшафтный дизайн", "Вылил лаву среди чужих домов.", Crime.LAVA, ""),
        new Article(258, "Салют заказывали?", "Взрыв среди домов или людей, даже если дом устоял.", Crime.STREET, ""),
        new Article(286, "Педаль не в пол", "Гнал на машине там, где ходят люди. Камера не спит.", "", "Штраф 32 ₭ письмом в Дію."),
        new Article(296, "Меч держи в ножнах", "Стоял перед полицией с оружием в руке и не убрал после двух просьб.", Crime.WEAPON, ""),
        new Article(299, "За кота ответишь", "Убил чужого питомца или деревенского кота.", Crime.PET, ""),
        new Article(432, "Сирена — не распродажа", "Кража или погром во время воздушной тревоги.", Crime.LOOT, ""),
        new Article(263, "Бабах в кармане", "Динамит, порох или кристалл Края при обыске. Мелкое дело сразу становится судебным.", "", "Прибавка к приговору. Находку уничтожают."),
        new Article(342, "Стоять значит стоять", "Побежал от наряда или отбивался при задержании.", "", "Прибавка к приговору."),
        new Article(332, "Граница — не калитка", "Въехал без штампа: перелетел, переплыл, прошёл лесом. Увидят на выезде.", "", "Штраф и запрет въезда; если граница была закрыта из-за войны — почти вдвое больше."),
        new Article(368, "Конверт не передавать", "Предложил деньги наряду или следователю.", "", "Прибавка к приговору, деньги — в вещдоки."),
        new Article(384, "Не ври следователю", "Врал на допросе или отказался от признания в суде.", "", "Прибавка за каждую ложь."),
        new Article(391, "Режим есть режим", "Колония: пропустил проверку, бродил после отбоя, подрался, прятал запрещённое.", "", "Взыскание. Три взыскания или драка с охраной — ШИЗО."),
        new Article(393, "Не досидел", "Побег из колонии. Сдался сам — досиживаешь остаток без суда и без прибавки.", Crime.ESCAPE, "К тому, что осталось.")
    );

    /** Права задержанного: каждое в моде действует. */
    public static final List<String> RIGHTS = List.of(
        "Молчать. «Без комментариев» не помогает, но и не вредит.",
        "Адвокат: свой за " + Custody.LAWYER_PRICE + " ₭ оспорит улики, бесплатный хотя бы придёт.",
        "Вещи. Обыск забирает всё, но законное возвращают на выходе. Наличные сразу кладут на карту.",
        "Нет улик — нет приговора: если признания не было, отпустят.",
        "Возместить ущерб: до приговора это заметно смягчает.",
        "Звонок: один, прямо с допроса. С хорошей характеристикой с работы — особенно полезный.",
        "Попросить показать запись: если на ней ничего не разобрать, улик станет меньше.",
        "Судимость не навсегда: гаснет сама — от двух дней за штраф до десяти за тяжкое. После половины срока снимут и раньше, в участке.",
        "Сдаться самому: мелочь — срок вдвое меньше, крупное — смягчение.",
        "В колонии: еда три раза в день, звонок в личное время, свидание, медик.",
        "Дела на воле ждут: пока вы под арестом, платежи, счета, смены и инспекторы стоят на месте.",
        "УДО: половина срока и три поощрения — идите к начальнику.",
        "Забыли — значит, забыли: три раза ушли от наряда, и дело приостановлено. Кроме долгов, побега, поджога, взрыва и дел из трёх статей.",
        "Давность: кто скрывается за границей, того сперва ищут, потом просят выдать, а потом дело списывают. Мелочь — за пару дней, тяжкое — за неделю с лишним.",
        "Гражданина Штайнбурга Штайнбург не выдаёт. Но и вернуться домой с делом за спиной не выйдет."
    );

    public static final List<String> SOFT = List.of("признание", "раскаяние", "возмещённый ущерб", "свой адвокат", "помощь следствию", "характеристика с работы");
    public static final List<String> HARD = List.of("несколько статей сразу", "прошлые приговоры", "условный срок", "сопротивление", "ложь", "взятка", "взрывчатка при себе");

    private Code() {
    }

    /** От самого мягкого до самого строгого для первого раза: признался и раскаялся — и наоборот. */
    static String range(String charge) {
        LawData.Record soft = new LawData.Record();
        soft.charge = charge;
        soft.evidence = 2;
        soft.confessed = true;
        soft.sorry = true;
        soft.lawyer = 1;
        LawData.Record hard = new LawData.Record();
        hard.charge = charge;
        hard.evidence = 3;
        hard.resisted = 1;
        hard.lies = 2;
        String a = Crime.text(Crime.verdict(soft, 0L));
        String b = Crime.text(Crime.verdict(hard, 0L));
        return a.equals(b) ? up(a) + "." : "От «" + a + "» до «" + b + "».";
    }

    private static String up(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    public static Article of(int number) {
        for (Article a : ARTICLES) {
            if (a.number == number) {
                return a;
            }
        }

        return null;
    }

    private static String name(int number) {
        Article a = of(number);
        return "ст. " + number + (a == null ? "" : " «" + a.title + "»");
    }

    /** Что добавит к делу найденное при обыске. */
    static String found(int bits) {
        return (bits & Search.BLAST) != 0 ? name(263) : "";
    }

    /** Статьи, которые приросли к делу по дороге. */
    static List<String> more(LawData.Record r) {
        List<String> l = new ArrayList<>();
        for (String c : Crime.also(r)) {
            String a = Crime.article(c);
            if (!l.contains(a) && !a.equals(Crime.article(r.charge))) {
                l.add(a);
            }
        }

        if ((r.found & Search.BLAST) != 0) {
            l.add(name(263));
        }

        if (r.resisted > 0) {
            l.add(name(342));
        }

        if (r.lies > 0) {
            l.add(name(384));
        }

        if (r.bribe) {
            l.add(name(368));
        }

        return l;
    }

    /** Что суд учёл в пользу и против. */
    static List<String> soft(LawData.Record r) {
        List<String> l = new ArrayList<>();
        if (r.confessed) {
            l.add("признание");
        }

        if (r.sorry) {
            l.add("раскаяние");
        }

        if (r.mercy > 0) {
            l.add("мольбу на коленях");
        }

        if (r.damage > 0 && r.paid) {
            l.add("возмещённый ущерб");
        }

        if (r.lawyer > 0) {
            l.add("свой адвокат");
        }

        return l;
    }

    static List<String> hard(LawData.Record r, long now) {
        List<String> l = new ArrayList<>();
        if (!Crime.also(r).isEmpty()) {
            l.add("статей в деле: " + (1 + Crime.also(r).size()));
        }

        if (r.convictions > 0) {
            l.add("прошлые приговоры: " + r.convictions);
        }

        if (r.probation > now) {
            l.add("условный срок ещё шёл");
        }

        if (r.mercy < 0) {
            l.add("спектакль на коленях");
        }

        if (r.resisted > 0) {
            l.add("сопротивление");
        }

        if (r.lies > 0) {
            l.add("ложь: " + r.lies);
        }

        if ((r.found & Search.BLAST) != 0) {
            l.add("взрывчатка при себе");
        } else if ((r.found & Search.FIRE) != 0 && r.charge.equals(Crime.ARSON)) {
            l.add("огниво при себе");
        } else if ((r.found & Search.WEAPON) != 0 && (r.charge.equals(Crime.ASSAULT) || r.charge.equals(Crime.COP))) {
            l.add("оружие при себе");
        }

        return l;
    }

    // ------------------------------------------------------------------ книга

    private static MutableComponent head(String s) {
        return Component.literal(s).withStyle(ChatFormatting.DARK_BLUE, ChatFormatting.BOLD);
    }

    public static ItemStack book() {
        List<Filterable<Component>> pages = new ArrayList<>();
        pages.add(Filterable.passThrough(Component.empty().append(head("КОДЕКС\nКРЕДИТОГРАДА\n\n")).append(Component.literal("Незнание закона не освобождает.\nЗнание — иногда.\n\nСтатьи — дальше, права — в конце.").withStyle(ChatFormatting.BLACK))));
        for (Article a : ARTICLES) {
            pages.add(
                Filterable.passThrough(
                    Component.empty()
                        .append(head("Статья " + a.number + "\n"))
                        .append(Component.literal(a.title + "\n\n").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC))
                        .append(Component.literal(a.text + "\n\n").withStyle(ChatFormatting.BLACK))
                        .append(Component.literal(a.punish()).withStyle(ChatFormatting.DARK_RED))
                )
            );
        }

        for (int i = 0; i < RIGHTS.size(); i += 3) {
            MutableComponent c = Component.empty().append(head("Ваши права\n\n"));
            for (int k = i; k < Math.min(RIGHTS.size(), i + 3); k++) {
                c.append(Component.literal("• " + RIGHTS.get(k) + "\n").withStyle(ChatFormatting.BLACK));
            }

            pages.add(Filterable.passThrough(c));
        }

        pages.add(
            Filterable.passThrough(
                Component.empty()
                    .append(head("Что учтёт суд\n\n"))
                    .append(Component.literal("Смягчает: " + String.join(", ", SOFT) + ".\n\n").withStyle(ChatFormatting.DARK_GREEN))
                    .append(Component.literal("Отягчает: " + String.join(", ", HARD) + ".").withStyle(ChatFormatting.DARK_RED))
            )
        );
        ItemStack s = new ItemStack(Items.WRITTEN_BOOK);
        s.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough("Кодекс Кредитограда"), "Горсовет", 0, pages, true));
        return s;
    }
}

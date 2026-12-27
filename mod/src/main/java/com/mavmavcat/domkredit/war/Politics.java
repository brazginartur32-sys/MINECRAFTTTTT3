package com.mavmavcat.domkredit.war;

import com.mavmavcat.domkredit.bank.BankService;
import com.mavmavcat.domkredit.bank.Wallet;
import com.mavmavcat.domkredit.rail.Country;
import com.mavmavcat.domkredit.rail.Messenger;
import com.mavmavcat.domkredit.road.RoadNet;
import com.mavmavcat.domkredit.road.RoadService;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Политика войны: президенты, переговоры, перемирия с двойным дном, настроения людей и то, чем всё кончится. Пишет в канал
 * «Политика без галстука» (и немного в соседние), а решения отдаёт {@link WarService}.
 *
 * <p>В текстах: {A} — кто начал, {B} — другая сторона, {K} — Кредитоград, {S} — Штайнбург, {X} — кто бьёт, {Y} — по кому; буква после —
 * падеж (а, у, е, о: «Штайнбурга», «Штайнбургу», «в Штайнбурге», «со Штайнбургом»); {pA}, {pK}… — президент; [pK:сказал/сказала] — по роду.
 */
final class Politics {
    /** Перемирие честное: дальше мир. */
    static final int PLAN_PEACE = 0;
    /** Срок выйдет — и сразу всё накопленное в небо. */
    static final int PLAN_STRIKE = 1;
    /** Срок выйдет — и тишина, пока не соберётся побольше людей. */
    static final int PLAN_WAIT = 2;
    /** Сорвут раньше срока. */
    static final int PLAN_BREAK = 3;
    static final int PLAN_EXTEND = 4;

    /** Президенты: имя и «ж» или «м». */
    private static final String[][][] LEADERS = {
        {{"Займов", "м"}, {"Процентова", "ж"}, {"Рассрочкин", "м"}, {"Копейкина", "ж"}, {"Залогов", "м"}},
        {{"фон Талер", "ж"}, {"Бергшталь", "м"}, {"Кранц", "ж"}, {"Вассерман", "м"}, {"Фогельзанг", "ж"}}
    };

    /** Чем кончаются войны: короткое имя для телефона. Захвата территорий здесь нет. */
    static final String[] OUTCOMES = {
        "Мирный договор", "Победа Кредитограда по очкам", "Победа Штайнбурга по очкам", "Заморозка конфликта", "Отставка президента", "Мир с посредниками", "Кончились ракеты", "Причина отпала", "Народная дипломатия",
        "Небо на замке", "Большая сделка", "Футбол вместо войны"
    };
    private static final int HONEST = 0;
    private static final int WIN_K = 1;
    private static final int WIN_S = 2;
    private static final int FREEZE = 3;
    private static final int RESIGN = 4;
    private static final int MEDIATOR = 5;
    private static final int EMPTY = 6;
    private static final int CAUSE = 7;
    private static final int PEOPLE = 8;
    private static final int AIRDEF = 9;
    private static final int TRADE = 10;
    private static final int CUP = 11;

    /** Поводы для ссоры: новость, как зовут спор потом и чем он может нелепо закончиться. */
    static final String[][] CAUSES = {
        {"{S} обвинил {Kа} в занижении курса кредо. Наш Нацбанк ответил: «Считать научитесь»", "курс кредо", "Два нацбанка сели считать вместе и нашли ошибку: в калькуляторе села батарейка. Курс сошёлся до копейки"},
        {"На границе пропал вагон с фарфором. Каждая сторона уверена, что его взяла другая", "пропавший вагон", "Вагон с фарфором нашёлся. Всё это время он стоял на запасном пути, а на нём — табличка «Не терять»"},
        {"Рыбаки двух стран не поделили реку: порваны сети, сломано два весла", "речные сети", "Рыбаки двух стран помирились сами: рыба ушла к морю, делить больше нечего. Сети связали обратно — одну на двоих"},
        {"В посольстве {Sа} нашли подслушивающее устройство в цветочном горшке", "цветочный горшок", "Экспертиза установила: в цветочном горшке был не жучок, а жук. Обычный. Его отпустили"},
        {"Карикатура на бургомистра {Sа} в кредитоградской газете вызвала дипломатический скандал", "карикатура", "Бургомистр признался, что карикатура висит у него над камином. Художника пригласили нарисовать вторую"},
        {"{S} закрыл транзит товаров. {K} назвал это блокадой", "транзит", "Транзит открыли: оказалось, шлагбаум просто заклинило, а признаться было неловко"},
        {"Военный патруль зашёл на чужую сторону «по ошибке навигатора»", "заблудившийся патруль", "Заблудившийся патруль вышел на связь: ребята третью неделю живут в кемпинге и просят не искать. Стороны посмеялись и подписали мир"},
        {"{S} требует вернуть холм у границы. На холме нет ничего, кроме коз", "козий холм", "Козы с холма ушли на ничейную землю. Спорить стало не о чем. Договор так и назвали — «Козий мир»"}
    };

    // ------------------------------------------------------------------ фразы

    private static final String[] PEACE = {
        "{pK} и {pS} обменялись открытками. На одной — метро, на другой — ратуша. Обе без подписи",
        "{K} и {S} договорились о совместной ярмарке. Не договорились, чья колбаса",
        "Парламент три часа обсуждал цвет новых лавочек. Победил зелёный. Оппозиция покинула зал",
        "{pS} [pS:приехал/приехала] в метро {Kа} и [pS:проехал/проехала] свою станцию. Охрана тоже",
        "Аналитики: угрозы войны нет. Последний раз они так говорили перед войной",
        "Министр обороны уехал в отпуск. Это лучшая новость за год",
        "Пограничники двух стран сыграли в шахматы. Ничья. Доску оставили на следующий раз",
        "{pK}: «С соседями надо дружить». {pS}: «Полностью согласны, начинайте»",
        "Опрос: 71 % жителей не помнят, как зовут министра иностранных дел. Он тоже не против",
        "Бюджет на оборону урезали на 3 %. Генералы урезали аппетит на 1 %",
        "{K} подарил {Sу} скамейку. {S} подарил {Kу} правила пользования скамейкой",
        "Совместные учения пожарных прошли успешно: тушить было нечего",
        "Посол {Sа} пожаловался на борщ. Через час извинился и попросил добавки"
    };
    private static final String[] TENSION = {
        "К границе подтягивают колонны. Местные снимают на телефоны, военные просят не снимать",
        "Послы вызваны в столицы. На вокзале их провожали молча",
        "{pA}: «Наше терпение не бесконечно». {pB}: «Наше тоже»",
        "Минобороны проводит учения у КПП. «Плановые», — говорят там",
        "Аналитики: «Пятьдесят на пятьдесят». Спасибо, аналитики",
        "Жители запасаются свечами, водой и пауэрбанками",
        "{pB} [pB:отменил/отменила] визит. Причина — «внезапно заболел зонт»",
        "{A} отозвал своих студентов. Студенты просят дать сдать сессию",
        "Телефон горячей линии между столицами занят. Оба трубку не кладут, оба молчат",
        "Источник в кабинете: «Все всё понимают, никто не хочет быть первым, кто уступит»",
        "{pK} [pK:обратился/обратилась] к нации. Речь длилась девять минут, слово «мир» прозвучало четыре раза, «но» — одиннадцать",
        "Биржа просела на слухах. Слухи выросли на бирже",
        "Командующий: «Войска там, где должны быть». Где именно — военная тайна и видно с дороги",
        "{pS}: «Мы не хотим войны». Источники заметили, что сказано это было в каске",
        "На заставе меняют фанерные мешки на настоящие. Нехороший знак",
        "Послы ещё раз поговорили. Главный итог: поговорили",
        "Социологи: 63 % жителей не понимают, из-за чего спор ({c}). Остальные притворяются"
    };
    private static final String[] ULTIMATUM = {
        "Срок ультиматума идёт. {pB} [pB:пьёт/пьёт] чай и [pB:молчит/молчит]",
        "{B} просит уточнить третий пункт ультиматума. В ультиматуме два пункта",
        "Дипломаты бегают по коридорам. Буквально: коридор длинный, времени мало",
        "Посольство {Aа} жжёт бумаги. Соседи жалуются на дым",
        "На вокзале столпотворение: поезда через границу отменены",
        "{pA}: «Мы ждём звонка». Телефон на столе. Камеры направлены на телефон",
        "Военные получили сухпайки. По два. Это много",
        "В магазинах кончились спички. Продавцы: «Так и до войны продадим всё»",
        "Последняя попытка: послы сели за стол. Стол круглый — уже прогресс"
    };
    private static final String[] WAR = {
        "День войны №{n}. Обе стороны заявляют об успехах. Дороги заявляют об обратном",
        "Переговоры не начались: стороны не договорились о форме стола",
        "Волонтёры собирают на ПВО. Помочь можно в приложении «Тревога»",
        "Ремонтные бригады работают круглосуточно. Принесите им досок или кирпича — закончат быстрее",
        "Посредники предложили перемирие. Ответа пока нет",
        "{A} и {B} обменялись нотами протеста. Ноты, говорят, были фальшивые",
        "{pK}: «Мы восстановим всё до последнего кирпича». Кирпичи согласились",
        "{pS}: «{S} выстоит». Рынок сегодня открылся вовремя, несмотря ни на что",
        "Парламент голосовал за военный бюджет. Тревога прервала на букве «в»",
        "Генерал показал карту. На карте всё под контролем. Карта прошлогодняя",
        "Счёт за войну: у нас сбито {shK}, попаданий {htK}; у них сбито {shS}, попаданий {htS}",
        "{pA} [pA:объяснил/объяснила] цели войны. Объяснение заняло сорок минут. Вопросов стало больше",
        "Из-за чего воюем — напоминаем: {c}. Да, всё ещё это",
        "Санкции: {K} больше не покупает штайнбуржские часы. Время пошло медленнее",
        "Санкции: {S} отказался от кредитоградской картошки. Штрудель с репой — новая реальность",
        "{pB} [pB:выступил/выступила] из бункера. Обои в бункере приличные",
        "Министр энергетики спит на электростанции. Говорит, так спокойнее. Ей",
        "Опрос: за мир {mK} % кредитоградцев и {mS} % штайнбуржцев. Политики читают внимательно, но медленно",
        "Интернет-провайдер сообщил, что ракеты не влияют на скорость. Скорость не согласна",
        "У КПП встретились два капитана. Поговорили. О рыбалке",
        "{pK} и {pS} впервые за неделю поздоровались. Через переводчика. Язык у обоих один",
        "Пресс-секретарь: «Комментариев не будет». Комментарий занял полчаса",
        "Синоптики обещают ясное небо. Все просят облаков",
        "Обе армии жалуются на грязь. Грязь ни на кого не жалуется",
        "Учёные подсчитали: на деньги одной ракеты можно купить целую улицу домов. Без кредита и без банка",
        "Штаб {Bа}: «Враг понёс потери». Штаб {Aа}: «Взаимно»",
        "Почта работает. Одно письмо шло через границу шесть дней и пришло с извинениями",
        "{pS} [pS:посетил/посетила] ремонтную бригаду и [pS:забил/забила] один гвоздь. Гвоздь переделали",
        "{pK} [pK:спустился/спустилась] в метро во время тревоги. Пассажиры попросили подвинуться",
        "Школы перешли на уроки в метро. География: «Следующая станция…»",
        "Музей войны собирает экспонаты заранее",
        "Нейтральные страны выразили озабоченность. Глубокую. Глубже, чем в прошлый раз",
        "В парламенте подрались из-за слова «перемирие». Потом заключили перемирие",
        "Шеф-повар «Адлера» готовит в подвале. Говорит, хлеб поднимается даже от взрывов",
        "Дирижёр оркестра двух городов: «Репетируем порознь, играть будем вместе»"
    };
    private static final String[] SKYLESS = {
        "Подозрительно тихо. Военные не комментируют, жители всё равно не спят",
        "Разведка: у {Xа} на складах осталось ракет на несколько больших налётов. Точнее знают только склады",
        "ПВО получило новую партию. Спасибо всем, кто скинулся"
    };
    private static final String[] DARK = {
        "Город без света. {pK}: «Энергетики — главные люди страны». Энергетикам некогда слушать",
        "Больница и метро на генераторах. Остальные — на свечах и честном слове",
        "Удар по станции назвали «ошибкой навигации». Навигация уволена",
        "Фонари не горят, зато звёзд — сколько угодно. Романтики просят их не радовать"
    };
    private static final String[] TRUCE = {
        "День тишины. Наблюдатели записали: «Слышно птиц»",
        "Перемирие держится. Наблюдатели держатся за каски",
        "Обе стороны обвиняют друг друга в подозрительной тишине",
        "{pA}: «Мы соблюдаем». {pB}: «Мы тоже соблюдаем, только лучше»",
        "Дороги чинят в три смены: успеть, пока не стреляют",
        "Рынок в {Sе} сегодня полон. Кто-то счастлив, кто-то считает людей",
        "Поезда снова ходят. Проводники улыбаются, но сидят у выхода",
        "Наблюдатели нашли у границы свежие следы грузовиков. Грузовики не нашли",
        "Послы пьют кофе. Второй день. Кофе заканчивается, перемирие — тоже",
        "Опрос: в мир верят {mK} % кредитоградцев и {mS} % штайнбуржцев. Верят — не значит знают",
        "Капитаны у КПП доиграли ту самую партию. Кто выиграл — засекретили",
        "Военные заявили, что «используют паузу для отдыха». Отдых привезли на двенадцати платформах",
        "{pK} и {pS} говорили по телефону двадцать минут. Из них пятнадцать — о погоде"
    };
    private static final String[] AFTER = {
        "Ремонтные бригады обеих стран получили по медали. И по отпуску",
        "Туристы вернулись. Спрашивают, где «та самая воронка». Воронок больше нет",
        "Комиссия выяснила причины войны ({c}). Отчёт на две страницы, картинок больше, чем слов",
        "{pK} и {pS} посадили дерево у границы. Дерево пока держит нейтралитет",
        "Сирены перевели на проверку раз в месяц. Собаки благодарны",
        "Книжный магазин продал все карты дорог: старые больше не нужны, новые — такие же"
    };
    /** Канал «ВСЁ ПРОПАЛО»: паника и враньё. */
    private static final String[] RUMORS = {
        "ВСЁ!!! Завтра ударят ВСЕМ! Источник — сосед снизу!!!",
        "Скупайте соль! Скупайте спички! Скупайте тех, кто скупает спички!",
        "Говорят, {pS} уже [pS:сбежал/сбежала]!!! Или просто [pS:вышел/вышла] за хлебом!!!",
        "В небе ОГРОМНАЯ тень!!! …это было облако. Но какое!!!",
        "Метро закроют! Дороги закроют! Меня закроют!",
        "У соседей новая ракета, летит сама, думает сама, обижается сама!!!",
        "Мне сон был: перемирие. СНАМ ВЕРИТЬ НЕЛЬЗЯ!!!",
        "Говорят, ультиматум писали с ошибками! Нас даже грамотно ненавидеть не хотят!!!",
        "Электричество кончится НАВСЕГДА! До вторника точно!!!"
    };
    /** «Вести Эльдарии»: взгляд с той стороны. */
    private static final String[] THEIRS = {
        "{pS}: «Мы защищаем свой порядок. И свои окна»",
        "В {Sе} открыли пункт обогрева при ратуше. Штрудель бесплатный, очередь — культурная",
        "Штадтверке: «Чиним по двенадцать часов. Просим противника соблюдать рабочий график»",
        "Жители {Sа} передают соседям: злимся на политиков, не на вас",
        "Рыночная площадь работает между тревогами. Просим не задерживаться у прилавков",
        "Городской совет проголосовал: воронки на мостовой — не парковочные места",
        "Опрос на площади: за мир {mS} %. Против — в основном те, кто живёт далеко от границы"
    };
    /** «Вестник Кредитограда»: официально. */
    private static final String[] OURS = {
        "Мэрия: разрушенное восстанавливаем по чертежам, блок в блок. Жителям ничего платить не нужно",
        "Напоминаем: при тревоге — метро, подвал, две стены. Телефон держите заряженным",
        "Город благодарит бригады и всех, кто приносит им материалы",
        "Мэрия просит не фотографировать работу ПВО. И не звать ракету «красиво пошла»",
        "За мир сейчас {mK} % горожан. Голос можно отдать в приложении «Тревога»",
        "Банк напоминает: платежи по кредитам принимаются и в укрытиях"
    };

    private static final String[] MEET = {
        "‼ Президенты встретятся сегодня: {pK} и {pS} согласились на личные переговоры. Место — «{place}», на полпути",
        "‼ Назначена встреча: {pK} и {pS}, один стол, две бутылки воды. Место — «{place}»",
        "‼ Посредники добились своего: {pK} и {pS} едут на переговоры в «{place}». Каждый на своей машине"
    };
    private static final String[] FAIL = {
        "Президенты встретились и разошлись через двенадцать минут. Рукопожатия не было, кофе остался",
        "Переговоры провалились: {pB} [pB:встал/встала] и [pB:вышел/вышла] на слове «{c}»",
        "Восемь часов переговоров. Итог: договорились говорить дальше. Когда — не договорились",
        "{pA} [pA:потребовал/потребовала] извинений. {pB} [pB:потребовал/потребовала] определения слова «извинения»",
        "Встреча президентов прошла «в конструктивном ключе». Ключ потеряли",
        "Подписали меморандум о намерении когда-нибудь подписать договор. Война продолжается",
        "Переговоры сорвал ветер: унёс проект договора в озеро. Копии не было"
    };
    private static final String[] TRUCED = {
        "🕊 ПЕРЕМИРИЕ на {days}. {pK} и {pS} пожали руки. С обеих сторон прекращают огонь прямо сейчас",
        "🕊 Подписано ПЕРЕМИРИЕ на {days}. Президенты даже улыбнулись. Один раз. Одновременно",
        "🕊 Договорились: {days} тишины. {pS}: «Дайте людям выспаться». {pK}: «Поддерживаю»"
    };
    private static final String[] HINT = {
        "Разведка: за время перемирия {X} подвёз к границе новые ракеты. «На всякий случай», — говорят там",
        "Замечены эшелоны под брезентом. Под брезентом что-то длинное. Наблюдатели просят не паниковать",
        "Вопрос дня: если мир, то зачем {Xу} столько ракет? Вопрос передали. Ответа нет",
        "Спутниковый снимок: у {Xа} прибавилось пусковых. Или это теплицы. Но теплицы так не маскируют"
    };
    private static final String[] STRIKE = {
        "Перемирие кончилось минута в минуту. Ещё через минуту {X} поднял в небо всё, что накопил",
        "Срок перемирия вышел — и {X} ударил сразу. Накопленная баллистика летит. {pY}: «Мы так и знали»",
        "Вот и ответ, зачем были эшелоны: {X} начал массированный удар в первую же минуту после перемирия"
    };
    private static final String[] SILENT = {
        "Перемирие истекло. Никто его не продлил и никто не стреляет. Военные говорят: такая тишина хуже сирены",
        "Срок перемирия вышел, а небо пустое. {pY}: «Не собирайтесь большими компаниями. Мы не шутим»",
        "Официально война снова идёт. Неофициально — тихо. {X} чего-то ждёт"
    };
    private static final String[] CROWD = {
        "Они ждали, пока на улицах станет людно. {X} ударил средь бела дня",
        "Днём, в самый людный час. {X} копил ракеты именно для этого. {pY}: «Этого мы не простим»",
        "Тишина кончилась там, где больше всего людей. {X} нанёс удар накопленной баллистикой"
    };
    /** Ждали людей, но не дождались — ударили просто так. */
    private static final String[] LATE = {
        "Тишина после перемирия кончилась: {X} поднял в небо всё, что копил. {pY}: «Мы так и знали»",
        "{X} выжидал — и ударил. Накопленная за перемирие баллистика уже летит",
        "Целые сутки не стреляли, и вот почему: {X} готовил массированный удар"
    };
    private static final String[] BROKEN = {
        "Перемирие сорвано раньше срока. Каждый говорит, что первым был другой",
        "Перемирие не дожило до конца: у границы снова стреляли. {X} уже запускает ракеты",
        "{pX} [pX:заявил/заявила] о «вынужденном ответе». На что ответ — уточняют"
    };
    private static final String[] LONGER = {
        "🕊 Перемирие продлили ещё на {days}. Обе стороны вздохнули. Неодновременно",
        "🕊 Ещё {days} тишины: {pK} и {pS} созвонились и решили «не портить, раз получается»"
    };
    private static final String[] ENERGY = {
        "🕊 Энергетическое перемирие: {days} стороны не бьют по электростанциям и Штадтверке. По остальному — не договорились",
        "🕊 {pK} и {pS} согласились не трогать свет: {days} без ударов по энергетике. Война войной, а холодильник жалко"
    };
    private static final String[] NIGHT = {
        "🕊 Режим тишины: {days} по ночам не стреляют. «Люди должны спать», — единственное, с чем согласились оба",
        "🕊 Договорились о тихих ночах на {days}. Днём, увы, всё по-прежнему"
    };
    private static final String[] SWAP = {
        "🤝 Обмен пленными: домой вернулись по {num} с каждой стороны. Сутки открыт гуманитарный коридор — тех, у кого за границей дом или работа, пропускают без вопросов",
        "🤝 На мосту обменялись пленными, {num} на {num}. На сутки открыт коридор для своих: фильтрации не будет. Обе стороны плакали одинаково"
    };
    private static final String[] SIREN = {
        "Переговоры прервала сирена. {X} ударил прямо во время встречи — {pX} [pX:говорит/говорит], что [pX:не знал/не знала]",
        "Президенты ещё сидели за столом, когда {X} поднял ракеты. Стол перевернули, договор не подписали"
    };

    /** Итоги: по два рассказа на каждый. */
    private static final String[][] ENDINGS = {
        {"Подписан мир. Войска возвращаются домой, граница открыта для всех", "Мирный договор подписан. Двенадцать страниц, две подписи, одно общее фото — и конец войне"},
        {"{S} признал: {K} выстоял и ответил сильнее. Войска расходятся, {S} платит репарации — границы прежние", "Война кончилась победой {Kа} по очкам. Чужой земли не взяли ни метра, зато ремонт оплатит {S}"},
        {"{K} согласился на условия {Sа}: войска домой, граница на месте, ремонт — за наш счёт", "Война кончилась в пользу {Sа}. Земля осталась у своих, а Кредитоград подписал неприятные бумаги"},
        {"Стреляют реже, потом совсем перестали. Договора нет, войска стоят у границы. Это называется «заморозка»", "Конфликт заморожен: не мир и не война. Поезда ходят, солдаты смотрят им вслед"},
        {"После протестов {pA} [pA:ушёл/ушла] в отставку. Преемник первым же указом остановил войну", "{pA} [pA:подал/подала] в отставку прямо в эфире. Новый президент поднял трубку и сказал: «Хватит»"},
        {"Посредники из трёх нейтральных стран усадили всех за стол и не выпускали, пока не подпишут. Подписали. С ними приехали бригады — чинят всё разом", "Мир при посредниках. Международная помощь уже в пути: ремонт пойдёт втрое быстрее"},
        {"Война кончилась по техническим причинам: ракеты закончились у обеих сторон в один день", "На складах пусто, на фронте тихо. Генералы пожали плечами, президенты — руки"},
        {"{cause}", "{cause}"},
        {"Миллион подписей с двух сторон границы. Люди просто вышли на дорогу к КПП, и солдаты опустили шлагбаум. Война окончена", "Мир подписали не президенты, а жители: петиция собрала столько голосов, что спорить с ней не решился никто"},
        {"ПВО научилось сбивать почти всё. {A} признал: запускать ракеты больше нет смысла. Мир", "Небо на замке: ракеты перестали долетать. Война кончилась, потому что стала бесполезной"},
        {"Большая сделка: общий рынок в обмен на тишину. Торговцы двух стран обнялись раньше президентов", "Войну закрыли контрактом: {K} даёт картошку и электричество, {S} — фарфор и часы. Подписано, печать, мир"},
        {"Спор решили матчем. {K} — {S}, 3:3, по пенальти победила дружба, хотя вратарь против. Война окончена", "Вместо наступления сыграли в футбол у границы. Счёт спорный, мир — настоящий"}
    };

    private Politics() {
    }

    // ------------------------------------------------------------------ подстановка

    static String side(int s) {
        return s == 0 ? WarService.HOME : WarService.foreign();
    }

    /** Город в другом падеже: «Кредитограда», «Штайнбургу», «в Штайнбурге». */
    static String bent(int s, String tail) {
        String n = side(s);
        return n.isEmpty() || "аеёиоуыэюяьй".indexOf(Character.toLowerCase(n.charAt(n.length() - 1))) >= 0 ? n : n + tail;
    }

    static String president(WarData d, int s) {
        return LEADERS[s][Math.floorMod(d.leader[s], LEADERS[s].length)][0];
    }

    private static boolean woman(WarData d, int s) {
        return LEADERS[s][Math.floorMod(d.leader[s], LEADERS[s].length)][1].equals("ж");
    }

    private static final Pattern GENDER = Pattern.compile("\\[p([ABKSXY]):([^/\\]]*)/([^\\]]*)]");
    private static final Pattern NAME = Pattern.compile("\\{(p?)([ABKSXY])([аую]|е|о)?}");

    private static int who(WarData d, char c, int x) {
        return switch (c) {
            case 'A' -> d.aggressor;
            case 'B' -> 1 - d.aggressor;
            case 'K' -> 0;
            case 'S' -> 1;
            case 'X' -> x;
            default -> 1 - x;
        };
    }

    /** x — кто бьёт (для {X} и {Y}). */
    static String fill(String t, WarData d, int x) {
        Matcher m = GENDER.matcher(t);
        StringBuilder b = new StringBuilder();
        while (m.find()) {
            m.appendReplacement(b, Matcher.quoteReplacement(woman(d, who(d, m.group(1).charAt(0), x)) ? m.group(3) : m.group(2)));
        }

        m.appendTail(b);
        m = NAME.matcher(b.toString());
        b = new StringBuilder();
        while (m.find()) {
            int s = who(d, m.group(2).charAt(0), x);
            String tail = m.group(3) == null ? "" : m.group(3).equals("о") ? "ом" : m.group(3);
            m.appendReplacement(b, Matcher.quoteReplacement(!m.group(1).isEmpty() ? president(d, s) : tail.isEmpty() ? side(s) : bent(s, tail)));
        }

        m.appendTail(b);
        String[] c = CAUSES[Math.floorMod(d.cause, CAUSES.length)];
        String out = b.toString().replace("{cause}", c[2]).replace("{c}", c[1]).replace("{n}", String.valueOf(1L + Math.max(0L, d.day - d.startedAt / 24000L)))
            .replace("{mK}", String.valueOf(d.mood[0])).replace("{mS}", String.valueOf(d.mood[1])).replace("{shK}", String.valueOf(d.shot[0])).replace("{shS}", String.valueOf(d.shot[1]))
            .replace("{htK}", String.valueOf(d.hits[0])).replace("{htS}", String.valueOf(d.hits[1])).replace("{num}", String.valueOf(12 + Math.floorMod(d.waves * 7 + d.day * 5, 40)));
        // имя с маленькой буквы («фон Талер») в начале фразы
        return out.isEmpty() ? out : Character.toUpperCase(out.charAt(0)) + out.substring(1);
    }

    static String days(int n) {
        return n == 1 ? "одни сутки" : n == 2 ? "двое суток" : n == 3 ? "трое суток" : n + " суток";
    }

    // ------------------------------------------------------------------ публикации

    static void say(MinecraftServer server, WarData d, String text, boolean loud) {
        say(server, d, Messenger.POLITICS, text, 1 - Math.max(0, d.aggressor), loud);
    }

    private static void say(MinecraftServer server, WarData d, int channel, String text, int x, boolean loud) {
        String t = fill(text, d, x);
        if (loud) {
            Messenger.post(server, channel, t, true);
        } else {
            Messenger.quiet(server, channel, t);
        }
    }

    /** Случайная фраза, которая давно не звучала. */
    private static String pick(WarData d, Random rng, int pool, String[] l) {
        int k = rng.nextInt(l.length);
        for (int i = 0; i < l.length && d.said.contains(pool * 100 + k); i++) {
            k = (k + 1) % l.length;
        }

        d.said.remove((Integer)(pool * 100 + k));
        d.said.add(pool * 100 + k);
        while (d.said.size() > 90) {
            d.said.remove(0);
        }

        return l[k];
    }

    private static long gap(WarData d, Random rng) {
        return switch (d.phase) {
            case WarData.TENSION -> 3600L + rng.nextInt(3600);
            case WarData.ULTIMATUM -> 1400L + rng.nextInt(1400);
            case WarData.WAR -> 3000L + rng.nextInt(3400);
            case WarData.TRUCE -> 4200L + rng.nextInt(4200);
            default -> 20000L + rng.nextInt(24000);
        };
    }

    private static void chatter(MinecraftServer server, WarData d, Random rng) {
        int x = rng.nextInt(2);
        int r = rng.nextInt(100);
        switch (d.phase) {
            case WarData.TENSION:
                say(server, d, r < 14 ? Messenger.PANIC : Messenger.POLITICS, r < 14 ? pick(d, rng, 7, RUMORS) : pick(d, rng, 1, TENSION), x, false);
                break;
            case WarData.ULTIMATUM:
                say(server, d, r < 20 ? Messenger.PANIC : Messenger.POLITICS, r < 20 ? pick(d, rng, 7, RUMORS) : pick(d, rng, 2, ULTIMATUM), x, false);
                break;
            case WarData.WAR: {
                boolean dark = com.mavmavcat.domkredit.grid.GridService.broken(server);
                if (dark && r < 40) {
                    say(server, d, Messenger.POLITICS, pick(d, rng, 5, DARK), x, false);
                } else if (r < 58) {
                    say(server, d, Messenger.POLITICS, pick(d, rng, 3, WAR), x, false);
                } else if (r < 68) {
                    say(server, d, Messenger.PANIC, pick(d, rng, 7, RUMORS), x, false);
                } else if (r < 82) {
                    say(server, d, Messenger.NEIGHBOR, pick(d, rng, 8, THEIRS), x, false);
                } else if (r < 94) {
                    say(server, d, Messenger.OFFICIAL, pick(d, rng, 9, OURS), x, false);
                } else {
                    say(server, d, Messenger.SKY, pick(d, rng, 10, SKYLESS), x, false);
                }

                break;
            }
            case WarData.TRUCE: {
                // копят — чаще видно по намёкам, но намёки бывают и пустыми
                boolean plot = d.plan == PLAN_STRIKE || d.plan == PLAN_WAIT || d.plan == PLAN_BREAK;
                boolean hint = r < (plot ? 45 : 14);
                say(server, d, hint ? Messenger.SKY : Messenger.POLITICS, hint ? pick(d, rng, 6, HINT) : pick(d, rng, 4, TRUCE), attacker(d), hint);
                break;
            }
            default:
                if (d.outcome >= 0 && d.day < d.quietUntil && r < 60) {
                    say(server, d, Messenger.POLITICS, pick(d, rng, 11, AFTER), x, false);
                } else {
                    say(server, d, Messenger.POLITICS, pick(d, rng, 0, PEACE), x, false);
                }
        }
    }

    /** Кто из двоих копит ракеты и ударит первым. */
    static int attacker(WarData d) {
        return d.plotter;
    }

    /** Коварнее та сторона, где война нужнее людям, — но чаще та, где сейчас нет игрока: иначе всё пройдёт мимо него. */
    private static int plot(MinecraftServer server, WarData d, Random rng) {
        boolean abroad = Targets.watchers(server, true).size() > Targets.watchers(server, false).size();
        int far = abroad ? 0 : 1;
        int hawk = d.mood[0] <= d.mood[1] ? 0 : 1;
        return rng.nextInt(100) < 70 ? far : hawk;
    }

    // ------------------------------------------------------------------ ход событий

    /** Раз в секунду. */
    static void tick(MinecraftServer server, WarData d, long now, Random rng) {
        if (d.nextPost > now + 48000L) {
            d.nextPost = now;
        }

        if (now >= d.nextPost) {
            boolean first = d.nextPost == 0L;
            d.nextPost = now + gap(d, rng);
            d.setDirty();
            if (!first) {
                chatter(server, d, rng);
            }
        }

        if (d.meetAt > now + 48000L) {
            d.meetAt = now + 2000L;
        }

        if (d.phase == WarData.WAR && d.meetAt > 0L && now >= d.meetAt) {
            d.meetAt = 0L;
            d.setDirty();
            meeting(server, d, now, rng);
        }
    }

    static void mood(WarData d, int s, int by) {
        d.mood[s] = Math.max(12, Math.min(92, d.mood[s] + by));
        d.setDirty();
    }

    /** Началась война: народ сплотился, миротворцев меньше. */
    static void began(WarData d) {
        d.mood[d.aggressor] = Math.max(34, d.mood[d.aggressor] - 8);
        d.mood[1 - d.aggressor] = Math.max(26, d.mood[1 - d.aggressor] - 20);
        d.meetAt = 0L;
        d.ambush = 0L;
        d.stock = 0;
        d.energyUntil = 0L;
        d.nightUntil = 0L;
        d.corridorUntil = 0L;
        d.coldUntil = 0L;
    }

    /** Новый день войны. */
    static void day(MinecraftServer server, WarData d, long now, Random rng) {
        long n = d.day - d.startedAt / 24000L;
        for (int s = 0; s < 2; s++) {
            mood(d, s, 3 + rng.nextInt(4));
        }

        if (d.meetAt > 0L || d.ambush > 0L) {
            return;
        }

        int avg = (d.mood[0] + d.mood[1]) / 2;
        boolean late = n >= (d.longWar ? 11L : 7L);
        // тянуть бесконечно не хочет никто: чем дольше и чем больше людей за мир, тем вероятнее встреча
        double talk = n < 1L ? 0.0 : (0.26 + Math.max(0, avg - 45) * 0.009 + (n - 1L) * 0.09) * (d.longWar ? 0.6 : 1.0);
        if (late || rng.nextDouble() < talk) {
            d.meetAt = now + 4000L + rng.nextInt(8000);
            d.setDirty();
            String t = pick(d, rng, 12, MEET).replace("{place}", neutral(server, rng));
            say(server, d, t, true);
            return;
        }

        // иногда война кончается без всяких переговоров
        if (n >= 2L && rng.nextDouble() < 0.035 * n) {
            finish(server, d, rng, new int[]{0, 0, 0, 0, 30, 0, d.waves > 8 ? 30 : 8, 12, avg > 62 ? 30 : 0, interceptors(d) ? 30 : 0, 0, 0});
        }
    }

    /** Где встречаются: место с карты дорог. */
    private static String neutral(MinecraftServer server, Random rng) {
        RoadNet net = RoadService.ready(server);
        List<String> l = new ArrayList<>();
        if (net != null) {
            for (RoadNet.Node q : net.nodes) {
                if (q.name != null && !q.name.isBlank() && (q.type == RoadNet.CAMP || q.type == RoadNet.LAKE || q.type == RoadNet.VIEW)) {
                    l.add(q.name);
                }
            }
        }

        return l.isEmpty() ? "Старая таможня" : l.get(rng.nextInt(l.size()));
    }

    static void meeting(MinecraftServer server, WarData d, long now, Random rng) {
        int avg = (d.mood[0] + d.mood[1]) / 2;
        long n = d.day - d.startedAt / 24000L;
        boolean late = n >= (d.longWar ? 11L : 7L);
        int peace = Math.max(4, Math.min(26, (avg - 45) / 2 + 6));
        int[] w = new int[]{46, late ? 60 : peace, late ? 0 : 20, d.energyUntil > now || late ? 0 : 10, d.nightUntil > now || late ? 0 : 7, late ? 0 : 10, late ? 0 : 8};
        switch (roll(w, rng)) {
            case 0: {
                int q = rng.nextInt(100);
                truce(server, d, now, q < 20 ? 1 : q < 76 ? 2 : 3, rng);
                break;
            }
            case 1:
                finish(server, d, rng, null);
                break;
            case 2:
                say(server, d, pick(d, rng, 13, FAIL), true);
                break;
            case 3:
                d.energyUntil = now + 48000L;
                say(server, d, pick(d, rng, 14, ENERGY).replace("{days}", days(2)), true);
                break;
            case 4:
                d.nightUntil = now + 48000L;
                say(server, d, pick(d, rng, 15, NIGHT).replace("{days}", days(2)), true);
                break;
            case 5:
                d.corridorUntil = now + 24000L;
                mood(d, 0, 4);
                mood(d, 1, 4);
                say(server, d, pick(d, rng, 16, SWAP), true);
                break;
            default: {
                int x = d.plotter = plot(server, d, rng);
                say(server, d, Messenger.POLITICS, pick(d, rng, 17, SIREN), x, true);
                mood(d, 1 - x, -8);
                WarService.salvo(server, d, 1 - x, 3, false);
            }
        }

        d.setDirty();
    }

    private static int roll(int[] w, Random rng) {
        int sum = 0;
        for (int v : w) {
            sum += v;
        }

        int r = rng.nextInt(Math.max(1, sum));
        for (int i = 0; i < w.length; i++) {
            r -= w[i];
            if (r < 0) {
                return i;
            }
        }

        return 0;
    }

    /** Перемирие: срок знают все, а план — только те, кто его задумал. */
    static void truce(MinecraftServer server, WarData d, long now, int n, Random rng) {
        int avg = (d.mood[0] + d.mood[1]) / 2;
        boolean late = d.day - d.startedAt / 24000L >= (d.longWar ? 11L : 7L);
        d.plan = d.off || late ? PLAN_PEACE : roll(new int[]{40 + Math.max(-20, (avg - 50) / 2), 19, 17, 8, 16}, rng);
        d.truceFrom = now;
        d.until = now + (d.plan == PLAN_BREAK ? (long)(n * 24000L * (0.3 + rng.nextDouble() * 0.5)) : n * 24000L);
        d.plotter = plot(server, d, rng);
        d.stock = 2 + n * 2 + rng.nextInt(3);
        mood(d, 0, 4);
        mood(d, 1, 4);
        String t = pick(d, rng, 18, TRUCED).replace("{days}", days(n));
        WarService.ceasefire(server, d, fill(t, d, 0) + ". Сбито у нас: " + d.shot[0] + ", попаданий: " + d.hits[0] + "; у соседей: " + d.shot[1] + " и " + d.hits[1], days(n));
    }

    /** Срок перемирия вышел. */
    static void expired(MinecraftServer server, WarData d, long now, Random rng) {
        int x = attacker(d);
        switch (d.off ? PLAN_PEACE : d.plan) {
            case PLAN_STRIKE:
                WarService.resume(server, d, "Перемирие истекло — и сразу массированный удар. В укрытие!");
                say(server, d, Messenger.POLITICS, pick(d, rng, 19, STRIKE), x, true);
                mood(d, 1 - x, -12);
                WarService.salvo(server, d, 1 - x, d.stock, false);
                d.stock = 0;
                break;
            case PLAN_WAIT:
                WarService.resume(server, d, "Перемирие истекло. Пока тихо — но война не окончена.");
                say(server, d, Messenger.POLITICS, pick(d, rng, 20, SILENT), x, true);
                d.ambush = now + 26000L;
                d.nextWave = d.ambush;
                break;
            case PLAN_BREAK:
                WarService.resume(server, d, "Перемирие сорвано. Война продолжается.");
                say(server, d, Messenger.POLITICS, pick(d, rng, 21, BROKEN), x, true);
                mood(d, 1 - x, -8);
                WarService.salvo(server, d, 1 - x, Math.max(2, d.stock / 2), false);
                d.stock = 0;
                break;
            case PLAN_EXTEND: {
                int n = 1 + rng.nextInt(2);
                d.until = now + n * 24000L;
                d.stock += n * 2;
                d.plan = roll(new int[]{62, 19, 19}, rng);
                say(server, d, pick(d, rng, 22, LONGER).replace("{days}", days(n)), true);
                break;
            }
            default:
                finish(server, d, rng, null);
        }

        d.setDirty();
    }

    /** Дождались: людей на улице достаточно (или ждать надоело). */
    static void sprung(MinecraftServer server, WarData d, int victim, Random rng, boolean crowd) {
        d.ambush = 0L;
        say(server, d, Messenger.POLITICS, pick(d, rng, crowd ? 23 : 24, crowd ? CROWD : LATE), 1 - victim, true);
        mood(d, victim, -10);
        mood(d, 1 - victim, 5);
        WarService.salvo(server, d, victim, Math.max(4, d.stock), crowd);
        d.stock = 0;
        d.setDirty();
    }

    // ------------------------------------------------------------------ чем кончилось

    private static boolean interceptors(WarData d) {
        int shot = d.shot[0] + d.shot[1];
        return shot >= 8 && shot >= 2 * (d.hits[0] + d.hits[1]);
    }

    /** Конец войны: итог выбирают счёт, настроения и случай. w — веса итогов (null — обычные). */
    static void finish(MinecraftServer server, WarData d, Random rng, int[] w) {
        int avg = (d.mood[0] + d.mood[1]) / 2;
        double k = d.hits[1] + d.shot[0] * 0.4;
        double s = d.hits[0] + d.shot[1] * 0.4;
        if (w == null) {
            w = new int[]{
                16, k > s * 1.35 + 2.0 ? 30 : 0, s > k * 1.35 + 2.0 ? 30 : 0, 10, 9, 12, d.waves > 8 ? 14 : 6, 14, avg >= 66 ? 22 : 0, interceptors(d) ? 18 : 0, 9, 8
            };
        }

        end(server, d, rng, roll(w, rng));
    }

    static void end(MinecraftServer server, WarData d, Random rng, int id) {
        long n = Math.max(1L, 1L + d.day - d.startedAt / 24000L);
        String text = fill(ENDINGS[id][rng.nextInt(2)], d, 0);
        d.outcome = id;
        d.history.add("№" + d.wars + " · " + n + " дн. · " + OUTCOMES[id]);
        while (d.history.size() > 6) {
            d.history.remove(0);
        }

        int rel = switch (id) {
            case WIN_K, WIN_S -> 38;
            case FREEZE -> 24;
            case EMPTY -> 42;
            case AIRDEF -> 46;
            case RESIGN -> 56;
            case PEOPLE -> 74;
            case CAUSE -> 70;
            default -> 63;
        };
        WarService.calm(server, d, text, id == FREEZE ? 3L : id == PEOPLE || id == CAUSE ? 9L : 6L, rel);
        switch (id) {
            case WIN_K:
                pay(server, 200, "репарации от соседей");
                Country.shock(server, -0.08);
                break;
            case WIN_S:
                Country.shock(server, 0.1);
                break;
            case FREEZE:
                d.coldUntil = d.day + 3L;
                break;
            case RESIGN:
                d.leader[d.aggressor] = (d.leader[d.aggressor] + 1 + rng.nextInt(3)) % LEADERS[d.aggressor].length;
                say(server, d, "Новый президент — {pA}. Первые слова: «Чинить, а не ломать»", false);
                break;
            case MEDIATOR:
                pay(server, 80, "гуманитарная помощь");
                Scars.hurry(server, d, 3.0);
                break;
            case PEOPLE:
                pay(server, 120, "благодарность миротворцам");
                break;
            case TRADE:
                Country.shock(server, -0.04);
                break;
            default:
        }

        for (int i = 0; i < 2; i++) {
            d.mood[i] = Math.max(d.mood[i], 60);
        }

        d.setDirty();
    }

    /** Выплата всем, кто сейчас в игре. */
    private static void pay(MinecraftServer server, int kredo, String what) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Wallet.earn(p, kredo, what);
        }
    }

    /** Автотест: все фразы с подстановкой — видно, не осталось ли скобок и верны ли падежи. */
    static List<String> debugAll(WarData d) {
        List<String> out = new ArrayList<>();
        for (String[] l : new String[][]{
            PEACE, TENSION, ULTIMATUM, WAR, SKYLESS, DARK, TRUCE, AFTER, RUMORS, THEIRS, OURS, MEET, FAIL, TRUCED, HINT, STRIKE, SILENT, CROWD, LATE, BROKEN, LONGER, ENERGY, NIGHT, SWAP, SIREN
        }) {
            for (String t : l) {
                out.add(fill(t.replace("{days}", days(2)).replace("{place}", "Тихий плёс"), d, out.size() % 2));
            }
        }

        for (String[] e : ENDINGS) {
            out.add(fill(e[0], d, 0));
            out.add(fill(e[1], d, 0));
        }

        for (String[] c : CAUSES) {
            out.add(fill(c[0], d, 0));
        }

        return out;
    }

    /** Договорённости, которые действуют прямо сейчас (для телефона). */
    static List<String> deals(WarData d, long now) {
        List<String> l = new ArrayList<>();
        if (d.phase == WarData.WAR) {
            if (d.meetAt > now) {
                l.add("Президенты скоро встретятся");
            }

            if (d.energyUntil > now) {
                l.add("Не бьют по энергетике");
            }

            if (d.nightUntil > now) {
                l.add("Ночью не стреляют");
            }

            if (d.corridorUntil > now) {
                l.add("Открыт коридор для своих");
            }

            if (d.ambush > now) {
                l.add("Подозрительно тихо");
            }
        } else if (d.phase == WarData.PEACE && d.coldUntil > d.day) {
            l.add("Войска ещё у границы");
        }

        return l;
    }
}

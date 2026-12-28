package com.mavmavcat.domkredit.entity;

/** Чем человек занят: сервер ставит номер, клиент рисует движение (PersonModel). */
public final class Act {
    /** Стоит, руки опущены. */
    public static final int STAND = 0;
    /** По стойке смирно. */
    public static final int ATTENTION = 1;
    /** Руки за спиной. */
    public static final int BACK = 2;
    /** Руки скрещены на груди. */
    public static final int CROSSED = 3;
    /** Говорит, жестикулирует. */
    public static final int TALK = 4;
    /** Бойцовская стойка; удар — обычный взмах рукой. */
    public static final int FIGHT = 5;
    public static final int PUSHUP = 6;
    public static final int PULLUP = 7;
    public static final int SIT = 8;
    /** Сидит и ест. */
    public static final int EAT = 9;
    /** Стоя работает руками: шьёт, моет, режет. */
    public static final int SEW = 10;
    public static final int SWEEP = 11;
    /** Сидит с книгой. */
    public static final int READ = 12;
    /** Руки за голову. */
    public static final int HANDS = 13;
    /** Лицом вниз на земле. */
    public static final int DOWN = 14;
    /** Идёт со скованными за спиной руками. */
    public static final int CUFFED = 15;
    /** Обыскивает. */
    public static final int FRISK = 16;
    /** Пишет в планшет. */
    public static final int WRITE = 17;
    /** Целится. */
    public static final int AIM = 18;
    /** Кричит и машет: болельщик, бунтарь. */
    public static final int CHEER = 19;
    /** Щит перед собой, дубинка наготове. */
    public static final int SHIELD = 20;
    /** Присел, закрыл голову руками. */
    public static final int COWER = 21;
    /** Без сознания, на спине. */
    public static final int OUT = 22;
    /** На корточках. */
    public static final int SQUAT = 23;
    /** Молотит грушу. */
    public static final int BOX = 24;
    /** Отдаёт честь. */
    public static final int SALUTE = 25;
    /** Говорит в рацию. */
    public static final int RADIO = 26;
    /** Несёт ящик. */
    public static final int CARRY = 27;
    /** Копает лопатой. */
    public static final int DIG = 28;
    /** Лежит на спине: спит без кровати, раненый. */
    public static final int LIE = 29;
    /** Оружие поперёк груди: часовой. */
    public static final int GUARD = 30;
    /** Руки в стороны: его обыскивают. */
    public static final int SPREAD = 31;

    /** Лицом вниз, руки на затылке: положили, но ещё не сковали. */
    public static final int PRONE = 32;
    /** Колено на спине лежащего, руки сводит в наручники. */
    public static final int PIN = 33;
    /** Ведёт задержанного под руку: правой и левой. */
    public static final int HOLD = 34;
    public static final int HOLD_LEFT = 35;
    /** Замахнулся дубинкой. */
    public static final int SWING = 36;
    /** На коленях, руки за голову. */
    public static final int KNEEL = 37;
    /** Армрестлинг: руки сцеплены, он одолевает, его одолевают. */
    public static final int ARM = 38;
    public static final int ARM_UP = 39;
    public static final int ARM_DOWN = 40;
    /** Прыжки «ноги врозь, руки вверх». */
    public static final int JACK = 41;
    /** Сидит с гитарой: левая на грифе, правая бьёт по струнам. */
    public static final int GUITAR = 42;
    /** «Ласточка»: согнут пополам, руки в наручниках задраны за спиной. */
    public static final int BENT = 43;
    /** Держит чужие заломленные руки высоко, другой рукой прижимает затылок: правая и левая стороны. */
    public static final int LIFT = 44;
    public static final int LIFT_LEFT = 45;
    /** Прижал ноги лежащего: на коленях, обе руки вниз. */
    public static final int LEGS = 46;
    /** Показывает пальцем: «Ты! Стоять!» */
    public static final int POINT = 47;
    /** Свистит в свисток. */
    public static final int WHISTLE = 48;
    /** Машет рукой: здоровается или зовёт. */
    public static final int WAVE = 49;
    /** Потягивается и зевает. */
    public static final int YAWN = 50;
    /** Стоит на стрёме: привалился, руки в карманах, голова крутится. */
    public static final int LOOKOUT = 51;
    /** Сидит на корточках и возится со шнурком. */
    public static final int LACE = 52;
    /** Говорит в мегафон. */
    public static final int LOUD = 53;
    /** Тащит под мышки: правой и левой. */
    public static final int HAUL = 54;
    public static final int HAUL_LEFT = 55;
    /** Уткнулся в телефон: можно и на ходу. */
    public static final int PHONE = 56;
    /** Снимает на телефон: держит перед собой двумя руками. */
    public static final int FILM = 57;
    /** Удочка перед собой, иногда подсекает. */
    public static final int FISH = 58;
    /** Опёрся кулаками на стол и навис. */
    public static final int LEAN = 59;
    /** Бьёт ладонью по столу. */
    public static final int SLAM = 60;
    /** Рукопожатие: правая рука вперёд. */
    public static final int SHAKE = 61;
    /** Последняя поза: для витрины в проверке. */
    public static final int LAST = SHAKE;

    private Act() {
    }

    /** Лежит: −1 — лицом вниз, 1 — на спине, 0 — нет. */
    public static int lying(int a) {
        return a == DOWN || a == PRONE ? -1 : a == OUT || a == LIE ? 1 : 0;
    }

    /** На руках наручники. */
    public static boolean cuffed(int a) {
        return a == DOWN || a == CUFFED || a == BENT;
    }

    /** Сидит за столом и борется на руках. */
    public static boolean arm(int a) {
        return a >= ARM && a <= ARM_DOWN;
    }

    /** Поза, в которой человек не ходит и не поворачивается к игроку. */
    public static boolean low(int a) {
        return a == PUSHUP || a == PULLUP || a == SIT || a == EAT || a == READ || a == DOWN || a == COWER || a == OUT || a == SQUAT || a == LIE || a == PRONE || a == PIN || a == KNEEL || arm(a) || a == JACK || a == GUITAR || a == LEGS || a == LACE;
    }
}

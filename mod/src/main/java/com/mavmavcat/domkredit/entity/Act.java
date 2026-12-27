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

    private Act() {
    }

    /** Поза, в которой человек не ходит и не поворачивается к игроку. */
    public static boolean low(int a) {
        return a == PUSHUP || a == PULLUP || a == SIT || a == EAT || a == READ || a == DOWN || a == COWER || a == OUT || a == SQUAT || a == LIE;
    }
}

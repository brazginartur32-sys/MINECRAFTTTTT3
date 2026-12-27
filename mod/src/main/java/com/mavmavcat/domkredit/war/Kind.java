package com.mavmavcat.domkredit.war;

/**
 * Что летит. Скорость — блоков в такт, высота — над целью, crater — радиус воронки, catchable — можно ли сбить стрелой или ПЗРК.
 */
public enum Kind {
    SHAHED("Шахед", "шахеды", 0.85, 42.0, 3.2, 0.62, true),
    JET("Реактивный дрон «Оса»", "реактивные дроны", 1.7, 52.0, 3.6, 0.5, true),
    CRUISE("Крылатая ракета «Кречет»", "крылатые ракеты", 2.6, 30.0, 4.8, 0.45, true),
    GLIDE("Планирующая бомба", "планирующие бомбы", 2.1, 150.0, 5.6, 0.2, false),
    BALLISTIC("Баллистическая ракета «Гром»", "баллистика", 5.2, 330.0, 6.6, 0.28, false),
    /** Наша ПВО: летит навстречу. */
    SAM("Ракета ПВО", "ПВО", 4.2, 0.0, 0.0, 0.0, false);

    public static final Kind[] ALL = values();
    public final String title;
    public final String many;
    public final double speed;
    public final double height;
    public final double crater;
    /** Насколько часто её сбивает ПВО. */
    public final double catchChance;
    public final boolean catchable;

    Kind(String title, String many, double speed, double height, double crater, double catchChance, boolean catchable) {
        this.title = title;
        this.many = many;
        this.speed = speed;
        this.height = height;
        this.crater = crater;
        this.catchChance = catchChance;
        this.catchable = catchable;
    }

    public static Kind of(int i) {
        return ALL[Math.floorMod(i, ALL.length)];
    }
}

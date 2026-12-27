package com.mavmavcat.domkredit.war;

/**
 * Что летит. Скорость — блоков в такт, высота — над целью, crater — радиус разрушений, force — сила ударной волны по живым,
 * catchable — можно ли сбить стрелой или ПЗРК.
 */
public enum Kind {
    SHAHED("Шахед", "шахеды", 0.9, 42.0, 4.8, 3.6, 0.6, true),
    JET("Реактивный дрон «Оса»", "реактивные дроны", 1.9, 52.0, 5.4, 4.0, 0.46, true),
    CRUISE("Крылатая ракета «Кречет»", "крылатые ракеты", 2.8, 30.0, 7.4, 5.4, 0.42, true),
    GLIDE("Планирующая бомба", "планирующие бомбы", 2.1, 150.0, 8.4, 6.2, 0.2, false),
    BALLISTIC("Баллистическая ракета «Гром»", "баллистика", 5.6, 330.0, 9.6, 7.2, 0.25, false),
    /** Наша ПВО: летит навстречу. */
    SAM("Ракета ПВО", "ПВО", 4.2, 0.0, 0.0, 0.0, 0.0, false),
    /** Горящие обломки сбитого: падают почти отвесно. */
    DEBRIS("Обломки", "обломки", 1.4, 0.0, 2.6, 1.8, 0.0, false),
    /** Вторичная детонация на месте прилёта: сама не летит. */
    BURST("Детонация", "детонации", 1.0, 0.0, 5.0, 3.6, 0.0, false);

    public static final Kind[] ALL = values();
    public final String title;
    public final String many;
    public final double speed;
    public final double height;
    public final double crater;
    public final double force;
    /** Насколько часто её сбивает ПВО. */
    public final double catchChance;
    public final boolean catchable;

    Kind(String title, String many, double speed, double height, double crater, double force, double catchChance, boolean catchable) {
        this.title = title;
        this.many = many;
        this.speed = speed;
        this.height = height;
        this.crater = crater;
        this.force = force;
        this.catchChance = catchChance;
        this.catchable = catchable;
    }

    /** Самостоятельная цель (не ПВО, не обломки и не вторичный взрыв). */
    public boolean raid() {
        return this.ordinal() < SAM.ordinal();
    }

    public static Kind of(int i) {
        return ALL[Math.floorMod(i, ALL.length)];
    }
}

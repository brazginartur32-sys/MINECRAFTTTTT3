package com.mavmavcat.domkredit.war;

/**
 * Что летит и как бьёт. Скорость — блоков в такт, высота — над целью, crater — радиус дыры, force — сила ударной волны по живым,
 * catchable — можно ли сбить стрелой или ПЗРК.
 *
 * <p>Характер разрушений у каждого свой: glass — на сколько блоков вылетают окна, shards — сколько осколков секут стены, deep — чем меньше,
 * тем глубже дыра, up — чем меньше, тем выше рушит этажи, fire — сколько горит.
 */
public enum Kind {
    /** Мотоцикл с крыльями: неглубокая дыра, много огня и осколков. */
    SHAHED("Шахед", "шахеды", 0.9, 42.0, 4.8, 3.8, 0.58, true, 26.0, 46, 3.2, 0.8, 3),
    JET("Реактивный дрон «Оса»", "реактивные дроны", 1.9, 52.0, 5.4, 4.2, 0.46, true, 30.0, 54, 3.0, 0.72, 2),
    /** Проходит сквозь стены и рвётся внутри: складывает этажи. */
    CRUISE("Крылатая ракета «Кречет»", "крылатые ракеты", 2.8, 30.0, 7.8, 5.6, 0.42, true, 42.0, 60, 2.4, 0.46, 2),
    /** КАБ: самая глубокая воронка. */
    GLIDE("Планирующая бомба", "планирующие бомбы", 2.1, 150.0, 8.8, 6.4, 0.2, false, 48.0, 50, 1.7, 0.42, 1),
    BALLISTIC("Баллистическая ракета «Гром»", "баллистика", 5.6, 330.0, 10.0, 7.4, 0.25, false, 56.0, 84, 1.9, 0.4, 2),
    /** Рассыпается над целью: много мелких воронок и море осколков. */
    CLUSTER("Кассетная ракета «Горох»", "кассетные ракеты", 5.2, 320.0, 3.1, 4.6, 0.25, false, 30.0, 120, 3.4, 0.9, 1),
    /** Наша ПВО: летит навстречу. */
    SAM("Ракета ПВО", "ПВО", 4.2, 0.0, 0.0, 0.0, 0.0, false, 0.0, 0, 1.0, 1.0, 0),
    /** Горящие обломки сбитого: падают почти отвесно. */
    DEBRIS("Обломки", "обломки", 1.4, 0.0, 2.6, 1.8, 0.0, false, 9.0, 8, 3.6, 0.9, 3),
    /** Вторичная детонация на месте прилёта: сама не летит. */
    BURST("Детонация", "детонации", 1.0, 0.0, 5.0, 3.6, 0.0, false, 16.0, 20, 3.0, 0.7, 3),
    /** Дежурный перехватчик: проносится над городом и бьёт по дронам. */
    FIGHTER("Перехватчик", "перехватчики", 3.4, 120.0, 0.0, 0.0, 0.0, false, 0.0, 0, 1.0, 1.0, 0);

    public static final Kind[] ALL = values();

    /** Одна штука: «шахед», «крылатая ракета». */
    public String one() {
        int k = this.title.indexOf(" «");
        String s = k < 0 ? this.title : this.title.substring(0, k);
        return Character.toLowerCase(s.charAt(0)) + s.substring(1);
    }

    public final String title;
    public final String many;
    public final double speed;
    public final double height;
    public final double crater;
    public final double force;
    /** Насколько часто её сбивает ПВО. */
    public final double catchChance;
    public final boolean catchable;
    public final double glass;
    public final int shards;
    public final double deep;
    public final double up;
    public final int fire;

    Kind(
        String title, String many, double speed, double height, double crater, double force, double catchChance, boolean catchable, double glass, int shards, double deep, double up,
        int fire
    ) {
        this.title = title;
        this.many = many;
        this.speed = speed;
        this.height = height;
        this.crater = crater;
        this.force = force;
        this.catchChance = catchChance;
        this.catchable = catchable;
        this.glass = glass;
        this.shards = shards;
        this.deep = deep;
        this.up = up;
        this.fire = fire;
    }

    /** Самостоятельная цель (не ПВО, не обломки и не вторичный взрыв). */
    public boolean raid() {
        return this.ordinal() < SAM.ordinal();
    }

    /** Падает почти отвесно из-под облаков: зениткам её не взять, только ракетам. */
    public boolean steep() {
        return this == BALLISTIC || this == CLUSTER;
    }

    /** Свои: ничего не взрывают. */
    public boolean ours() {
        return this == SAM || this == FIGHTER;
    }

    public static Kind of(int i) {
        return ALL[Math.floorMod(i, ALL.length)];
    }
}

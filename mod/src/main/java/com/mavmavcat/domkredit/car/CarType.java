package com.mavmavcat.domkredit.car;

public enum CarType {
    // Размеры — по новым моделям (tools/gen_cars.py). seatY — высота сиденья: глаза сидящего на 1,02 выше,
    // то есть в салоне между линией окон и крышей; лобовое свободно.
    // Сиденье водителя слева (seatX > 0 — левый борт), чуть позади центра.
    MINI("mini", "Хэтчбек «Малютка»", 0, 40, 0.55F, 0.012F, 5.5F, 1.7F, 1.8F, 0.45F, 0.34F, -0.19F,
        "Маленькая и смешная, но довезёт куда угодно. Легко паркуется даже в лесу."),
    SEDAN("sedan", "Седан «Степь»", 1, 20, 0.78F, 0.016F, 4.6F, 1.85F, 1.8F, 0.45F, 0.34F, -0.125F,
        "Семейный седан: мягкий ход, большой багажник, приличная скорость по равнине."),
    SUV("suv", "Внедорожник «Медведь»", 2, 14, 0.72F, 0.015F, 4.2F, 1.95F, 2.0F, 0.65F, 0.375F, 0.0F,
        "Высокий клиренс, багажник на крыше и запаска. Лезет в горы как по асфальту."),
    SPORT("sport", "Спорткар «Молния»", 3, 40, 1.2F, 0.032F, 5.2F, 1.95F, 1.4F, 0.35F, 0.375F, -0.25F,
        "Низкий красный кабриолет с антикрылом. Самая быстрая машина в мире кубов.");

    public final String id;
    public final String title;
    public final int currency;
    public final int price;
    public final float maxSpeed;
    public final float accel;
    public final float turn;
    public final float width;
    public final float height;
    public final float seatY;
    public final float seatX;
    public final float seatZ;
    public final String description;

    CarType(
        String id, String title, int currency, int price, float maxSpeed, float accel, float turn, float width, float height, float seatY, float seatX,
        float seatZ, String description
    ) {
        this.id = id;
        this.title = title;
        this.currency = com.mavmavcat.domkredit.bank.Wallet.CUR;
        this.price = price * com.mavmavcat.domkredit.bank.BankService.COPPER_VALUE[currency];
        this.maxSpeed = maxSpeed;
        this.accel = accel;
        this.turn = turn;
        this.width = width;
        this.height = height;
        this.seatY = seatY;
        this.seatX = seatX;
        this.seatZ = seatZ;
        this.description = description;
    }

    public int kmh() {
        return Math.round(this.maxSpeed * 20.0F * 3.6F);
    }

    public static CarType byId(String id) {
        for (CarType t : values()) {
            if (t.id.equals(id)) {
                return t;
            }
        }

        return MINI;
    }

    public static CarType byIndex(int i) {
        CarType[] v = values();
        return v[Math.max(0, Math.min(v.length - 1, i))];
    }
}

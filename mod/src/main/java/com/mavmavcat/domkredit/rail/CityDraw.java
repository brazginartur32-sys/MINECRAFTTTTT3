package com.mavmavcat.domkredit.rail;

import com.mavmavcat.domkredit.house.Blueprint;

/** Доводка чертежей для других построек мода: заборы, решётки и ступеньки соединяются с соседями сразу в чертеже. */
public final class CityDraw {
    private CityDraw() {
    }

    public static void finish(Blueprint b) {
        CityArch.finish(b);
    }

    /** Обход постройки ногами от входа: на всех ли этажах можно побывать и нет ли дыр. */
    public static java.util.List<String> walk(Blueprint b, int doorX, int doorZ, int floors, int fh) {
        return CityHomes.walk(b, doorX, doorZ, floors, fh);
    }
}

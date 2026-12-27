package com.mavmavcat.domkredit;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Страховка от падений: ошибка в одной системе мода (дороги, метро, банк…) не роняет весь мир
 * и не выкидывает игрока с сервера — она пишется в лог (первые разы подробно, потом изредка),
 * а остальная игра идёт дальше.
 */
public final class Safe {
    private static final Map<String, AtomicInteger> ERRORS = new ConcurrentHashMap<>();

    /** Проверка: эти системы молчат (городу незачем строиться, когда смотрим колонию). */
    public static java.util.Set<String> off = java.util.Set.of();

    private Safe() {
    }

    public static void run(String name, Runnable r) {
        if (off.contains(name)) {
            return;
        }

        try {
            r.run();
        } catch (RuntimeException | LinkageError e) {
            report(name, e);
        }
    }

    public static void report(String name, Throwable e) {
        int n = ERRORS.computeIfAbsent(name, k -> new AtomicInteger()).incrementAndGet();
        if (n <= 3) {
            DomKredit.LOGGER.error("Дом в кредит: ошибка в «{}» (раз {}), игра продолжается", name, n, e);
        } else if (n % 1000 == 0) {
            DomKredit.LOGGER.error("Дом в кредит: ошибка в «{}» повторилась уже {} раз: {}", name, n, e.toString());
        }
    }

    /** Сколько раз падала система (для автотестов). */
    public static int count(String name) {
        AtomicInteger c = ERRORS.get(name);
        return c == null ? 0 : c.get();
    }

    public static int total() {
        int t = 0;
        for (AtomicInteger c : ERRORS.values()) {
            t += c.get();
        }

        return t;
    }
}

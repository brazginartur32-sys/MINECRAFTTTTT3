package com.mavmavcat.domkredit.mobile;

import com.mavmavcat.domkredit.DomKredit;
import com.mavmavcat.domkredit.metro.MetroNet;
import com.mavmavcat.domkredit.metro.MetroService;
import com.mavmavcat.domkredit.rail.RailConfig;
import com.mavmavcat.domkredit.rail.RailLine;
import com.mavmavcat.domkredit.rail.RailNet;
import com.mavmavcat.domkredit.rail.RailRoute;
import com.mavmavcat.domkredit.rail.RailService;
import com.mavmavcat.domkredit.road.RoadNet;
import com.mavmavcat.domkredit.road.RoadService;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Подсказки игроку, пока мод проектирует мир.
 *
 * Дороги, метро, электричка и город появляются только после того, как мод спроектирует
 * всю карту (на телефоне это 5–15 минут). Всё это время мир выглядит пустым, а если выйти
 * из мира, расчёт начинается заново. Оригинал пишет об этом только в «Навигаторе»
 * телефона, поэтому здесь показываем статус над хотбаром и сообщаем, когда всё готово.
 * Механики не меняются: только читаем состояние мода.
 */
public final class CityStatus {
    private static long startedMs = -1L;
    private static boolean roadsDone;
    private static boolean metroDone;
    private static boolean railDone;
    private static boolean broken;
    private static boolean first = true;

    private CityStatus() {
    }

    public static void reset() {
        startedMs = -1L;
        roadsDone = false;
        metroDone = false;
        railDone = false;
        first = true;
    }

    public static void tick(MinecraftServer server) {
        if (broken || !MobileConfig.get().statusMessages || server.getTickCount() % 40 != 3) {
            return;
        }
        if (server.getPlayerList().getPlayers().isEmpty()) {
            return;
        }
        try {
            update(server);
        } catch (Throwable t) {
            // Другая версия «Дома в кредит» с изменёнными внутренностями — просто молчим.
            broken = true;
            DomKredit.LOGGER.warn("Подсказки о стройке города отключены: {}", t.toString());
        }
    }

    private static void update(MinecraftServer server) {
        if (startedMs < 0L) {
            startedMs = System.currentTimeMillis();
        }
        if (first) {
            // Что уже было готово при загрузке мира — не объявляем повторно.
            first = false;
            MetroNet m = MetroNet.get(server);
            RailNet r = RailNet.get(server);
            roadsDone = !RoadService.enabled() || RoadNet.get(server).ready;
            metroDone = roadsDone && (!MetroService.enabled() || m.planned || !m.failure.isEmpty());
            railDone = metroDone && (!RailConfig.get().enabled || r.planned || !r.failure.isEmpty());
        }
        long min = (System.currentTimeMillis() - startedMs) / 60000L;
        String waited = min < 1 ? "меньше минуты" : min + " мин";

        boolean roadsOn = RoadService.enabled();
        boolean roadsReady = !roadsOn || RoadNet.get(server).ready;
        if (!roadsReady) {
            bar(server, "Дом в кредит: проектирую дороги, метро и электричку… прошло " + waited
                    + ". Не выходите из мира, иначе придётся начинать сначала.");
            return;
        }
        if (!roadsDone) {
            roadsDone = true;
            if (roadsOn) {
                chat(server, "Дороги спроектированы! Они строятся вокруг вас, пока вы гуляете. Навигатор и такси в телефоне уже работают.");
            }
        }

        boolean metroOn = MetroService.enabled();
        MetroNet metro = MetroNet.get(server);
        boolean metroPending = metroOn && !metro.planned && metro.failure.isEmpty();
        if (metroPending) {
            bar(server, "Дом в кредит: дороги готовы, проектирую метро… прошло " + waited + ". Не выходите из мира.");
            return;
        }
        if (!metroDone) {
            metroDone = true;
            if (metroOn && metro.planned) {
                chat(server, "Метро спроектировано: тоннели строятся, статус — в приложении «Метро» на телефоне.");
            }
        }

        RailConfig rc = RailConfig.get();
        RailNet rail = RailNet.get(server);
        boolean railPending = rc.enabled && !rail.planned && rail.failure.isEmpty();
        if (railPending) {
            bar(server, "Дом в кредит: проектирую электричку до " + rc.city("а") + "… прошло " + waited
                    + ". Сервер может ненадолго замереть — это нормально.");
            return;
        }
        if (!railDone) {
            railDone = true;
            if (rc.enabled && rail.planned) {
                chat(server, railMessage(rc));
            } else if (rc.enabled && !rail.failure.isEmpty()) {
                chat(server, "Электричку здесь не построить: " + rail.failure);
            }
        }
    }

    private static String railMessage(RailConfig rc) {
        StringBuilder sb = new StringBuilder("Электричка спроектирована! Вокзал «" + rc.homeStation + "»");
        RailLine line = RailService.line();
        if (line != null && line.route.stops.length > 0) {
            RailRoute.Stop home = line.route.stops[0];
            double[] p = line.route.at(home.s());
            sb.append(" — у X ").append((int) p[0]).append(", Z ").append((int) p[2]);
        }
        sb.append(". Город ").append(rc.foreignCity).append(" — на конечной, за границей: нужен загранпаспорт (Дія → Подорожі) и билет в приложении «Электричка».");
        return sb.toString();
    }

    private static void bar(MinecraftServer server, String text) {
        Component c = Component.literal(text).withStyle(ChatFormatting.YELLOW);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            // под арестом внизу экрана свои надписи: приказы, расчёт, мини-игры
            if (com.mavmavcat.domkredit.law.LawService.jailed(p)) {
                continue;
            }

            p.displayClientMessage(c, true);
        }
    }

    private static void chat(MinecraftServer server, String text) {
        Component c = Component.literal("[Дом в кредит] ").withStyle(ChatFormatting.GOLD)
                .append(Component.literal(text).withStyle(ChatFormatting.WHITE));
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            p.displayClientMessage(c, false);
        }
        DomKredit.LOGGER.info(text);
    }
}

package com.mavmavcat.domkredit.rail;

import com.mavmavcat.domkredit.ModItems;
import com.mavmavcat.domkredit.entity.Act;
import com.mavmavcat.domkredit.entity.ModNpc;
import com.mavmavcat.domkredit.law.Lines;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Чем занят житель, пока стоит на месте: рыбак — с удочкой, пекарь месит, стражник заложил руки за спину,
 * на вокзале смотрят в телефон. Каждые несколько секунд поза другая, и у соседей она не одинаковая.
 */
final class CityManners {
    /** Сколько тиков держится одна поза. */
    private static final int BEAT = 170;

    /** word — чем занят (CityFolk.Spot.what), item — вещь для рабочих поз, acts — из чего выбирать. */
    private record Manner(String word, Item item, int... acts) {
    }

    private static final Manner[] MANNERS = {
        new Manner("торгую цветами", Items.POPPY, Act.LOUD, Act.CARRY, Act.STAND, Act.WAVE),
        new Manner("торгую посудой", Items.BOWL, Act.LOUD, Act.SEW, Act.CROSSED, Act.STAND),
        new Manner("торгую тканями", Items.STRING, Act.LOUD, Act.CARRY, Act.SEW, Act.CROSSED),
        new Manner("торгую книгами", Items.BOOK, Act.CARRY, Act.LOUD, Act.CROSSED, Act.YAWN),
        new Manner("порядком", null, Act.BACK, Act.LOOKOUT, Act.CROSSED, Act.BACK),
        new Manner("страже", null, Act.BACK, Act.BACK, Act.CROSSED, Act.LOOKOUT),
        new Manner("рыбачу", Items.FISHING_ROD, Act.FISH),
        new Manner("чиню сети", Items.STRING, Act.SEW, Act.SEW, Act.YAWN),
        new Manner("ухаживаю за садом", Items.WOODEN_SHOVEL, Act.DIG, Act.DIG, Act.CROSSED),
        new Manner("огороде", Items.WOODEN_SHOVEL, Act.DIG, Act.DIG, Act.LOOKOUT),
        new Manner("жду пассажиров", null, Act.LOOKOUT, Act.CROSSED, Act.PHONE),
        new Manner("ношу заказы", Items.BOWL, Act.CARRY, Act.WRITE, Act.CARRY),
        new Manner("официант", Items.BOWL, Act.CARRY, Act.WRITE, Act.BACK),
        new Manner("спасатель", null, Act.LOOKOUT, Act.CROSSED, Act.WHISTLE, Act.BACK),
        new Manner("учу детей", Items.BOOK, Act.POINT, Act.CARRY, Act.TALK, Act.WRITE),
        new Manner("лечу людей", Items.PAPER, Act.WRITE, Act.CARRY, Act.STAND),
        new Manner("смотритель", null, Act.BACK, Act.YAWN, Act.LOOKOUT, Act.BACK),
        new Manner("чиним и убираем", Items.BRUSH, Act.SWEEP, Act.SWEEP, Act.CROSSED),
        new Manner("на складе", Items.BARREL, Act.CARRY, Act.WRITE, Act.CARRY),
        new Manner("строю дома", Items.IRON_SHOVEL, Act.DIG, Act.SEW, Act.LOOKOUT),
        new Manner("разделываю рыбу", Items.COD, Act.SEW, Act.SEW, Act.YAWN),
        new Manner("при церкви", null, Act.BACK, Act.ATTENTION, Act.STAND),
        new Manner("пеку хлеб", Items.BREAD, Act.SEW, Act.CARRY, Act.SEW),
        new Manner("за прилавком", Items.SALMON, Act.SEW, Act.CROSSED, Act.LOUD),
        new Manner("букеты", Items.CORNFLOWER, Act.SEW, Act.CARRY, Act.STAND),
        new Manner("инструменты", Items.IRON_AXE, Act.CARRY, Act.CROSSED, Act.SEW),
        new Manner("торгую", null, Act.CROSSED, Act.LOUD, Act.STAND),
        new Manner("выбираю, что купить", null, Act.POINT, Act.CROSSED, Act.STAND, Act.SEW),
        new Manner("прицениваюсь", null, Act.CROSSED, Act.WRITE, Act.POINT, Act.STAND),
        new Manner("памятник", null, Act.BACK, Act.FILM, Act.CROSSED, Act.POINT),
        new Manner("фонтана", null, Act.PHONE, Act.FILM, Act.CROSSED, Act.YAWN, Act.BACK),
        new Manner("набережной", null, Act.BACK, Act.PHONE, Act.FILM, Act.YAWN),
        new Manner("берегу", null, Act.BACK, Act.PHONE, Act.LOOKOUT, Act.YAWN),
        new Manner("в парке", null, Act.BACK, Act.PHONE, Act.YAWN, Act.STAND),
        new Manner("поезд", null, Act.PHONE, Act.LOOKOUT, Act.CROSSED, Act.YAWN),
        new Manner("в кафе", Items.HONEY_BOTTLE, Act.CARRY, Act.PHONE, Act.CROSSED),
        new Manner("ужинаю", Items.BREAD, Act.CARRY, Act.PHONE, Act.CROSSED),
        new Manner("загораю", null, Act.YAWN, Act.CROSSED, Act.BACK),
        new Manner("экспонаты", null, Act.BACK, Act.POINT, Act.FILM, Act.CROSSED),
        new Manner("в церковь", null, Act.ATTENTION, Act.BACK),
        new Manner("в очереди", null, Act.CROSSED, Act.PHONE, Act.YAWN, Act.BACK),
        new Manner("за ребёнком", null, Act.PHONE, Act.LOOKOUT, Act.WAVE),
        new Manner("машину", null, Act.LOOKOUT, Act.PHONE, Act.POINT),
        new Manner("жду", null, Act.PHONE, Act.CROSSED, Act.YAWN, Act.LOOKOUT),
        new Manner("", Items.PAPER, Act.WRITE, Act.STAND, Act.CROSSED, Act.PHONE)
    };

    private CityManners() {
    }

    private static int roll(int slot, int tick) {
        return Mth.murmurHash3Mixer(slot * 7919 + (tick + slot * 61) / BEAT * 104729) & 0x7FFFFFFF;
    }

    /** Пришёл на место и стоит: занятие по месту. */
    static void stand(CityNpcEntity npc, String what) {
        if ((npc.tickCount + npc.slot * 61) % BEAT != 0 && npc.act() != Act.STAND || npc.tickCount % 5 != 0 && npc.act() == Act.STAND) {
            return;
        }

        for (Manner m : MANNERS) {
            if (what.contains(m.word)) {
                put(npc, m.acts[roll(npc.slot, npc.tickCount) % m.acts.length], m.item);
                return;
            }
        }
    }

    /** На ходу: кто-то с телефоном, кто-то с покупками, остальные — руки свободны. */
    static void walk(CityNpcEntity npc, int slot) {
        int k = Mth.murmurHash3Mixer(slot * 31 + npc.tickCount / 700) & 15;
        put(npc, k < 2 ? Act.PHONE : k == 2 ? Act.CARRY : k == 3 ? Act.BACK : Act.STAND, k == 2 ? Items.BREAD : null);
    }

    private static void put(CityNpcEntity npc, int act, Item item) {
        boolean phone = act == Act.PHONE || act == Act.FILM;
        boolean empty = act == Act.CROSSED || act == Act.BACK || act == Act.YAWN || act == Act.LOOKOUT || act == Act.WAVE || act == Act.POINT || act == Act.WHISTLE || act == Act.ATTENTION || act == Act.TALK || act == Act.LOUD;
        npc.habit(act, phone ? ModItems.PHONE : empty ? null : item);
    }

    // ------------------------------------------------------------------ за прилавком и за столом

    /** Продавцы, чиновники, начальники: каждые две секунды смотрят, чем заняться и кого позвать. */
    static void post(CityNpcEntity npc) {
        int k = roll(npc.slot, npc.tickCount) % 5;
        switch (npc.role()) {
            case CityNpcEntity.MARKET -> {
                Item[] goods = {Items.CARROT, Items.BREAD, Items.COD, Items.HONEY_BOTTLE};
                int stall = Math.floorMod(npc.slot - CityLife.MARKET_SLOT, goods.length);
                put(npc, new int[]{Act.CARRY, Act.CROSSED, Act.SEW, Act.STAND, Act.WAVE}[k], goods[stall]);
                cry(npc, "city.sell." + stall);
            }
            case CityNpcEntity.TAXI -> put(npc, new int[]{Act.LOOKOUT, Act.CROSSED, Act.PHONE, Act.YAWN, Act.LOOKOUT}[k], null);
            case CityNpcEntity.EXCHANGE -> put(npc, new int[]{Act.WRITE, Act.SEW, Act.CROSSED, Act.WRITE, Act.YAWN}[k], k == 1 ? ModItems.TALER : Items.PAPER);
            case CityNpcEntity.CLERK -> put(npc, new int[]{Act.WRITE, Act.WRITE, Act.STAND, Act.YAWN, Act.CROSSED}[k], Items.PAPER);
            default -> put(npc, new int[]{Act.WRITE, Act.CROSSED, Act.STAND, Act.BACK, Act.PHONE}[k], Items.PAPER);
        }
    }

    /** Зазывает покупателей, если есть кого звать. */
    private static void cry(CityNpcEntity npc, String key) {
        if (npc.speaking() || npc.gaping() || npc.getRandom().nextInt(9) != 0 || !(npc.level().getNearestPlayer(npc, 13.0) instanceof ServerPlayer p) || p.distanceTo(npc) < 3.0F
            || com.mavmavcat.domkredit.war.Hours.closed(p.level().getServer(), true, com.mavmavcat.domkredit.war.Hours.Place.SHOP) != null) {
            return;
        }

        String line = Lines.pick(p, key);
        npc.gesture(Act.LOUD, 40 + line.length(), null);
        npc.bubble(line);
    }

    /** Для проверки: сколько разных занятий у тех, кто рядом. */
    static List<Integer> acts(ServerPlayer p, double far) {
        List<Integer> l = new ArrayList<>();
        for (ModNpc n : p.level().getEntitiesOfClass(CityNpcEntity.class, p.getBoundingBox().inflate(far))) {
            l.add(n.act());
        }

        return l;
    }
}

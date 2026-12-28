package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.DomKredit;
import com.mavmavcat.domkredit.entity.Act;
import com.mavmavcat.domkredit.entity.EscortEntity;
import com.mavmavcat.domkredit.entity.ModNpc;
import com.mavmavcat.domkredit.entity.OfficerEntity;
import com.mavmavcat.domkredit.entity.PatrolCarEntity;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** Проверка в игре: каждый такт сцены смотрит, что никто не стоит в стене, над полом и на крыше. В обычной игре выключена. */
public final class Watch {
    static boolean on;
    private static final Map<String, Integer> SEEN = new HashMap<>();
    private static final List<String> BAD = new ArrayList<>();
    /** Высота в прошлый такт: кто как раз спускается с уступа, тот не «висит». */
    private static final Map<String, Double> TALL = new HashMap<>();
    private static int ticks;

    private Watch() {
    }

    public static void start() {
        on = true;
        ticks = 0;
        SEEN.clear();
        BAD.clear();
        Walk.lost = 0;
    }

    /** Что заметили с начала (или с прошлого вопроса). */
    public static List<String> bad() {
        List<String> l = new ArrayList<>(BAD);
        BAD.clear();
        SEEN.clear();
        return l;
    }

    public static int ticks() {
        return ticks;
    }

    public static int lost() {
        return Walk.lost;
    }

    static void look(Scene s) {
        ticks++;
        // стаскивают с забора или крыши: в воздухе он законно
        boolean down = s.step().equals("снизу") || s.step().equals("стаскивают");
        if (s.esc != null && !down && !EscortEntity.seated(s.esc.mode()) && s.esc.mode() != EscortEntity.PULLUP && !s.title.equals("побег: лаз") && !s.title.equals("побег: верёвка")) {
            place(s, "задержанный", s.esc.position());
        }

        List<ModNpc> all = new ArrayList<>(s.cast);
        if (s instanceof Event e) {
            all.addAll(e.lent);
        }

        for (ModNpc n : all) {
            if (n.isAlive() && !(n.getVehicle() instanceof PatrolCarEntity) && !n.isSleeping() && n.act() != Act.SIT && n.act() != Act.EAT && n.act() != Act.READ && n.act() != Act.PULLUP && !(n instanceof OfficerEntity o && o.settled()) && !hops(n)) {
                place(s, n.getName().getString(), n.position());
            }
        }
    }

    /** Сам перепрыгнул через стул или спрыгнул со ступеньки, по-настоящему: это не «завис в воздухе». */
    private static boolean hops(ModNpc n) {
        return !n.noPhysics && !n.onGround() && Math.abs(n.getDeltaMovement().y) > 0.05 && n.fallDistance < 3.3;
    }

    private static void place(Scene s, String who, Vec3 v) {
        String w = Walk.wrong(s.level, v);
        double[] q = Colony.local(s.server, v);
        if (w != null && w.contains("Bed")) {
            // лежит на койке: так и надо
            return;
        }

        if (w == null && Campus.ready(s.server) && q[0] > 39 && q[0] < 97 && q[2] > 13 && q[2] < 62 && q[1] > 3.6) {
            w = "на крыше";
        }

        Double was = TALL.put(who, v.y);
        if (w == null || w.equals("в воздухе") && was != null && was - v.y > 0.06 && was - v.y < 1.2) {
            return;
        }

        // на такт-другой коснуться косяка — не беда
        String key = s.title + "/" + s.step() + "/" + who;
        if (SEEN.merge(key, 1, Integer::sum) == 4) {
            note(s, who + " " + w, v);
        }
    }

    static void way(Scene s, Vec3 from, List<Vec3> l) {
        double top = from.y;
        for (Vec3 v : l) {
            top = Math.max(top, v.y);
        }

        if (top - Math.max(from.y, l.isEmpty() ? from.y : l.get(l.size() - 1).y) > 2.2) {
            note(s, "дорога поднимается на " + Math.round(top - from.y), from);
        }
    }

    private static void note(Scene s, String what, Vec3 v) {
        double[] q = Colony.local(s.server, v);
        String t = "сцена «" + s.title + "», шаг «" + s.step() + "»: " + what + " @ " + BlockPos.containing(v).toShortString() + String.format(" (%.1f, %.1f, %.1f)", q[0], q[1], q[2]);
        BAD.add(t);
        DomKredit.LOGGER.info("ПРОВЕРКА МЕСТА: {}", t);
    }
}

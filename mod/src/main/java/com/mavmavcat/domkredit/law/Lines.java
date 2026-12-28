package com.mavmavcat.domkredit.law;

import com.mavmavcat.domkredit.DomKredit;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/**
 * Реплики по случаям (data/domkredit/lines/*.txt). У каждого игрока свой перемешанный мешок на каждый случай:
 * фраза не повторится, пока не прозвучали все остальные.
 */
public final class Lines {
    private static final String[] FILES = {"colony", "war", "run", "law", "president"};
    private static final Map<String, List<String>> ALL = new HashMap<>();
    private static final Map<String, ArrayDeque<Integer>> BAGS = new HashMap<>();
    private static final Map<String, Integer> LAST = new HashMap<>();
    private static final Random RANDOM = new Random();

    private Lines() {
    }

    private static Map<String, List<String>> all() {
        if (ALL.isEmpty()) {
            for (String f : FILES) {
                try (InputStream in = Lines.class.getResourceAsStream("/data/domkredit/lines/" + f + ".txt")) {
                    if (in == null) {
                        DomKredit.LOGGER.error("Нет файла реплик {}", f);
                        continue;
                    }

                    read(new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)));
                } catch (IOException e) {
                    DomKredit.LOGGER.error("Реплики {} не прочитались", f, e);
                }
            }
        }

        return ALL;
    }

    private static void read(BufferedReader r) throws IOException {
        List<String> now = null;
        for (String s = r.readLine(); s != null; s = r.readLine()) {
            s = s.strip();
            if (s.isEmpty() || s.startsWith("# ")) {
                continue;
            }

            if (s.startsWith("#")) {
                now = ALL.computeIfAbsent(s.substring(1), k -> new ArrayList<>());
            } else if (now != null) {
                now.add(s);
            }
        }
    }

    public static void reset() {
        BAGS.clear();
        LAST.clear();
    }

    public static boolean has(String key) {
        return all().containsKey(key);
    }

    private static String raw(UUID who, String key) {
        List<String> l = all().get(key);
        if (l == null || l.isEmpty()) {
            DomKredit.LOGGER.warn("Нет реплик «{}»", key);
            return "…";
        }

        String id = key + "@" + who;
        ArrayDeque<Integer> bag = BAGS.computeIfAbsent(id, k -> new ArrayDeque<>());
        if (bag.isEmpty()) {
            List<Integer> n = new ArrayList<>();
            for (int i = 0; i < l.size(); i++) {
                n.add(i);
            }

            Collections.shuffle(n, RANDOM);
            // последняя прошлого круга не должна стать первой нового
            if (n.size() > 1 && n.get(0).equals(LAST.get(id))) {
                Collections.swap(n, 0, n.size() - 1);
            }

            bag.addAll(n);
        }

        int i = bag.poll();
        LAST.put(id, i);
        return l.get(i);
    }

    /** Реплика для игрока; more — пары «что заменить, на что». */
    public static String pick(ServerPlayer p, String key, Object... more) {
        String s = raw(p.getUUID(), key);
        if (s.indexOf('{') < 0) {
            return s;
        }

        for (int i = 0; i + 1 < more.length; i += 2) {
            s = s.replace("{" + more[i] + "}", String.valueOf(more[i + 1]));
        }

        LawData.Record r = Custody.rec(p);
        String name = p.getName().getString();
        return s.replace("{имя}", name)
            .replace("{кличка}", r.nick.isEmpty() ? name : r.nick)
            .replace("{срок}", Crime.left(r.termLeft))
            .replace("{статья}", Crime.article(r.charge));
    }
}

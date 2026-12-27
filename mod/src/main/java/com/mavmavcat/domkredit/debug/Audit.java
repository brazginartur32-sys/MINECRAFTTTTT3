package com.mavmavcat.domkredit.debug;

import com.mavmavcat.domkredit.DomKredit;
import com.mavmavcat.domkredit.metro.MetroNet;
import com.mavmavcat.domkredit.metro.MetroService;
import com.mavmavcat.domkredit.rail.RailNet;
import com.mavmavcat.domkredit.rail.RailService;
import com.mavmavcat.domkredit.road.RoadJoints;
import com.mavmavcat.domkredit.road.RoadNet;
import com.mavmavcat.domkredit.road.RoadService;
import com.mavmavcat.domkredit.road.RoadTerrain;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.level.material.MapColor;

/**
 * Проверка мира без игрока: выключена, пока сервер не запущен с -Ddkm.audit=1 (проект) или 2 (ещё и настоящие блоки).
 * Печатает строки «AUDIT …» и гасит сервер. Игрокам не мешает: без ключа — одна проверка поля за тик.
 */
public final class Audit {
    private static final int MODE = Integer.getInteger("dkm.audit", 0);
    private static boolean planned;
    private static boolean finished;
    private static long since;
    private static int spot = -1;
    private static final List<int[]> SPOTS = new ArrayList<>();
    private static int bad;
    private static int seen;

    private Audit() {
    }

    public static boolean on() {
        return MODE > 0;
    }

    private static void say(String f, Object... a) {
        DomKredit.LOGGER.info("AUDIT " + String.format(Locale.ROOT, f, a));
    }

    public static void tick(MinecraftServer server) {
        if (MODE == 0 || finished) {
            return;
        }

        if (since == 0L) {
            since = System.currentTimeMillis();
        }

        if (MODE == 8) {
            for (String l : com.mavmavcat.domkredit.rail.CityBuilder.walk()) {
                say("%s", l);
            }

            for (String l : com.mavmavcat.domkredit.rail.CityBuilder.check()) {
                say("%s", l);
            }

            for (String l : com.mavmavcat.domkredit.rail.CityBuilder.debugFloors(System.getProperty("dkm.types", "TOWNHOUSE,VILLA,RIVER"))) {
                say("%s", l);
            }

            done(server);
            return;
        }

        if (!planned) {
            RoadNet net = RoadNet.get(server);
            MetroNet m = MetroNet.get(server);
            RailNet r = RailNet.get(server);
            if (net.ready && m.planned && (r.planned || !r.failure.isEmpty()) && RoadService.settled(server) && (net.rail >= 3 || !r.failure.isEmpty())) {
                planned = true;
                plan(server, net, m, r);
                if (MODE == 1) {
                    done(server);
                }
            } else if (System.currentTimeMillis() - since > 600000L) {
                say("НЕ СПЛАНИРОВАНО за 10 минут: дороги %s, метро %s, электричка %s %s, rail=%d", net.ready, m.planned, r.planned, r.failure, net.rail);
                done(server);
            }

            return;
        }

        if (MODE == 3) {
            int left = RailService.debugBuildCity(server, 4000L);
            if (left == 0) {
                for (String l : com.mavmavcat.domkredit.rail.CityBuilder.audit(server.overworld())) {
                    say("ГОРОД %s", l);
                }

                for (String l : com.mavmavcat.domkredit.rail.CityBuilder.renovationTest(server)) {
                    say("ГОРОД %s", l);
                }

                cityPicture(server.overworld(), 400, "audit_city.png");
                cityPicture(server.overworld(), 2, "audit_floor.png");
                cityPicture(server.overworld(), 7, "audit_floor2.png");
                oblique(server.overworld(), 1, "audit_south.png");
                oblique(server.overworld(), -1, "audit_north.png");
                done(server);
            } else {
                say("город: осталось %d", left);
            }

            return;
        }

        if (MODE == 4) {
            int left = MetroService.debugBuildSome(server, 24);
            if (left <= 0) {
                metro(server);
                done(server);
            } else if (server.getTickCount() % 10 == 0) {
                say("метро: осталось %d", left);
            }

            return;
        }

        if (MODE == 5 || MODE == 6) {
            border(server);
            return;
        }

        if (MODE == 7) {
            roads(server);
            return;
        }

        if (MODE == 12) {
            war(server);
            return;
        }

        if (MODE == 13) {
            springs(server);
            return;
        }

        if (MODE == 11) {
            for (int k = 0; k < 6; k++) {
                for (String l : RailService.debugTraffic(300000, 77L + k, k >= 2)) {
                    say("ДВИЖЕНИЕ %d %s: %s", k, k >= 2 ? "со светом-мигалкой" : "спокойно", l);
                }
            }

            done(server);
            return;
        }

        if (MODE == 9) {
            grid(server);
            return;
        }

        if (MODE == 10) {
            itself(server);
            return;
        }

        physical(server);
    }

    private static long dry = -1L;
    private static long drySince;

    /** Режим 13: город строится как в игре, с тактами жидкостей; считает лишнюю лаву и воду без сторожа и с ним. */
    private static void springs(MinecraftServer server) {
        ServerLevel level = server.overworld();
        if (dry == -1L) {
            int[] box = com.mavmavcat.domkredit.rail.CityBuilder.worldBox();
            int g = (int)Math.floor(com.mavmavcat.domkredit.rail.CityLife.point(0.0, 60.0, 0.0).y);
            com.mavmavcat.domkredit.road.RoadTerrain t = new com.mavmavcat.domkredit.road.RoadTerrain(level);
            int top = -99;
            int high = 0;
            int all = 0;
            for (int x = box[0]; x <= box[2]; x += 16) {
                for (int z = box[1]; z <= box[3]; z += 16) {
                    int h = t.surface(x, z) - g;
                    top = Math.max(top, h);
                    high += h > 12 ? 1 : 0;
                    all++;
                }
            }

            say("РЕЛЬЕФ города: улицы на %d, гора до +%d, выше 12 блоков %d%% площади", g, top, high * 100 / all);
            if (Boolean.getBoolean("dkm.relief")) {
                done(server);
                return;
            }

            com.mavmavcat.domkredit.rail.CityKeeper.debugOff(true);
            dry = 0L;
            return;
        }

        if (dry == 0L) {
            int left = RailService.debugCityLeft(server);
            // крайние чанки достраиваются вместе с перегоном — их не ждём, но даём жидкостям минуту растечься
            if (left > 12) {
                drySince = server.getTickCount();
            }

            if (server.getTickCount() - drySince > 600L) {
                say("без сторожа: %s", com.mavmavcat.domkredit.rail.CityKeeper.debugCount(server));
                com.mavmavcat.domkredit.rail.CityKeeper.debugOff(false);
                dry = server.getTickCount();
            } else if (server.getTickCount() % 400 == 0) {
                say("город: осталось %d", left);
            }

            return;
        }

        // дальше город держим в памяти и даём сторожу поработать
        long t = server.getTickCount() - dry;
        if (t % 200 == 1) {
            RailService.debugHoldCity(server);
        }

        if (t == 1500L) {
            say("со сторожем: %s", com.mavmavcat.domkredit.rail.CityKeeper.debugCount(server));
            for (String l : com.mavmavcat.domkredit.rail.CityBuilder.audit(level)) {
                if (l.startsWith("клеток") || l.startsWith("не держится")) {
                    say("ГОРОД %s", l);
                }
            }

            cityPicture(level, 400, "audit_city.png");
            done(server);
        }
    }

    private static long warFrom = -1L;
    private static long warSeen;
    private static long warDay = -1L;
    private static int warPhase = -1;
    private static final long[] ALERT = {-1L, -1L};
    private static final int[] LAST = new int[4];

    /** Режим 12: несколько дней войны без игрока, ускоренно. Печатает тревоги, посты и цены — читать глазами. */
    private static void war(MinecraftServer server) {
        com.mavmavcat.domkredit.war.WarData d = com.mavmavcat.domkredit.war.WarData.get(server);
        long now = com.mavmavcat.domkredit.bank.BankService.now(server);
        int days = Integer.getInteger("dkm.days", 5);
        if (warFrom < 0L) {
            warFrom = now;
            com.mavmavcat.domkredit.war.WarService.alone = true;
            d.aggressor = 1;
            d.cause = 2;
            d.tenseFrom = now;
            d.omenAt = now + 14000L;
            d.step = 0;
            d.setDirty();
            server.tickRateManager().requestGameToSprint(24000 * (days + 6));
        }

        String clock = String.format("д%d %02d:%02d", now / 24000L, (now / 1000L + 6L) % 24L, now % 1000L * 60L / 1000L);
        if (d.phase != warPhase) {
            warPhase = d.phase;
            say("%s === фаза %d", clock, warPhase);
        }

        if (d.phase == com.mavmavcat.domkredit.war.WarData.PEACE && d.wars == 0 && d.omenAt <= 0L && now - warFrom > 40000L) {
            // помирились до войны: проверить надо и её
            say("%s помирились без войны — начинаем командой", clock);
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "война начать");
        }

        for (int s = 0; s < 2; s++) {
            boolean on = com.mavmavcat.domkredit.war.WarService.alert(s == 1);
            if (on && ALERT[s] < 0L) {
                ALERT[s] = now;
                LAST[s] = d.shot[s];
                LAST[2 + s] = d.hits[s];
            } else if (!on && ALERT[s] >= 0L) {
                say("%s ОТБОЙ %s: длилась %d с, сбито %d, попаданий %d, цены +%.0f%%", clock, s == 0 ? "К" : "Ш", (now - ALERT[s]) / 20L, d.shot[s] - LAST[s], d.hits[s] - LAST[2 + s],
                    (com.mavmavcat.domkredit.war.WarEconomy.prices(server, s == 1) - 1.0) * 100.0);
                ALERT[s] = -1L;
            }
        }

        for (com.mavmavcat.domkredit.rail.Messenger.Post q : com.mavmavcat.domkredit.rail.Messenger.get(server).posts) {
            long id = com.mavmavcat.domkredit.rail.Messenger.debugId(q);
            if (id > warSeen) {
                warSeen = id;
                int c = com.mavmavcat.domkredit.rail.Messenger.debugChannel(q);
                say("%s [%s] %s", clock, com.mavmavcat.domkredit.rail.Messenger.channelName(c), com.mavmavcat.domkredit.rail.Messenger.debugText(q));
            }
        }

        if (now / 24000L != warDay) {
            warDay = now / 24000L;
            say("%s ---- день: курс %.2f, надбавка %.2f, дома ×%.2f, разрушений %d, настроение %d/%d", clock, com.mavmavcat.domkredit.rail.Country.get(server).rate, com.mavmavcat.domkredit.war.WarEconomy.wage(server, false),
                com.mavmavcat.domkredit.war.WarEconomy.homes(server), d.scars.size(), d.mood[0], d.mood[1]);
        }

        if (now - warFrom > 24000L * (days + 3) || d.wars > 0 && d.phase == com.mavmavcat.domkredit.war.WarData.PEACE && now - warFrom > 72000L) {
            say("ВОЙНА ПРОМОТАНА: дней %d, волн %d, сбито %d/%d, попаданий %d/%d", (now - warFrom) / 24000L, d.waves, d.shot[0], d.shot[1], d.hits[0], d.hits[1]);
            done(server);
        }
    }

    /** Режим 10: стройка идёт сама, как при игроке, который стоит на месте. */
    public static boolean alone() {
        return MODE == 10;
    }

    private static String stage = "";
    private static long stageAt;
    private static int warTurn;

    /** Достроится ли страна сама до ста процентов (от этого зависит, бывает ли война) и за сколько. */
    private static void itself(MinecraftServer server) {
        if (server.getTickCount() % 400 != 0) {
            return;
        }

        String left = com.mavmavcat.domkredit.war.WarService.missing(server);
        long now = System.currentTimeMillis();
        if (left == null) {
            // достроилось — значит, война теперь возможна: начинаем её командой, как это сделает игрок
            if (warTurn == 0) {
                say("ГОТОВО НА СТО: %d с, тактов %d", (now - since) / 1000L, server.getTickCount());
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "война начать");
            } else if (warTurn == 1) {
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "война налёт массированный");
            } else if (warTurn == 5) {
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "война мир");
            }

            say("война: фаза %d, готовность 100 %%", com.mavmavcat.domkredit.war.WarService.phase(server));
            if (++warTurn > 7) {
                done(server);
            }
        } else if (warTurn > 0) {
            say("ГОТОВНОСТЬ ПРОПАЛА после начала войны: %s", left);
            done(server);
        } else if (!left.equals(stage)) {
            stage = left;
            stageAt = now;
            say("готовность: %s", left);
        } else if (now - stageAt > 180000L) {
            say("ЗАСТРЯЛО: %s", left);
            for (String l : RoadService.debugLeft(server)) {
                say("  не построено: %s", l);
            }

            done(server);
        }
    }

    private static int gridAt;
    private static long gridSince;

    /** Электростанция, опоры и фонари: где встали, все ли линии сошлись к станции. */
    private static void grid(MinecraftServer server) {
        ServerLevel level = server.overworld();
        com.mavmavcat.domkredit.grid.GridData d = com.mavmavcat.domkredit.grid.GridData.get(server);
        if (gridSince == 0L) {
            gridSince = System.currentTimeMillis();
        }

        if (gridAt == Integer.MAX_VALUE) {
            police(server);
            return;
        }

        if (!d.planned || d.station && !com.mavmavcat.domkredit.grid.GridService.ready(server)) {
            if (System.currentTimeMillis() - gridSince > 240000L) {
                say("СЕТЬ НЕ ПОСТРОЕНА: %s %s, столбцов %d", d.planned, d.failure, d.cols);
                done(server);
            }

            return;
        }

        if (gridAt == 0) {
            RoadNet net = RoadNet.get(server);
            say("станция: %s %s (%d,%d,%d) поворот %d, до посёлка %.0f, опор %d", d.station, d.failure, d.x, d.y, d.z, d.turn,
                Math.hypot(d.x + d.sizeX() / 2.0 - net.hubX, d.z + d.sizeZ() / 2.0 - net.hubZ), d.poles.size());
            int[] b = {d.x - 24, d.z - 24, d.x + d.sizeX() + 24, d.z + d.sizeZ() + 24};
            for (int s = 0; s < 4; s++) {
                look(level, b, d.y - 6, 52, s, "audit_grid" + s + ".png");
            }
        }

        // опоры: загружаем их чанки понемногу, сервис строит сам
        long until = System.nanoTime() + 1_000_000_000L;
        while (gridAt < d.poles.size() && System.nanoTime() < until) {
            com.mavmavcat.domkredit.grid.GridData.Pole p = d.poles.get(gridAt++);
            RoadService.buildAround(server, p.x, p.z);
            com.mavmavcat.domkredit.grid.GridService.debugPole(level, p);
        }

        if (gridAt >= d.poles.size()) {
            int up = 0;
            int gone = 0;
            int wired = 0;
            double worst = 0.0;
            for (int i = 0; i < d.poles.size(); i++) {
                com.mavmavcat.domkredit.grid.GridData.Pole p = d.poles.get(i);
                up += p.built ? 1 : 0;
                gone += p.gone ? 1 : 0;
                BlockPos at = new BlockPos(p.x, p.y, p.z);
                level.getChunk(at);
                if (level.getBlockEntity(at) instanceof com.mavmavcat.domkredit.grid.PylonBlockEntity be && be.link() != null) {
                    wired++;
                    worst = Math.max(worst, Math.sqrt(be.link().distSqr(at)));
                } else if (p.built && i > 0) {
                    say("опора без провода: %d (%d,%d,%d) от %d", i, p.x, p.y, p.z, p.parent);
                }
            }

            int tight = 0;
            for (int i = 0; i < d.poles.size(); i++) {
                for (int j = 0; j < i; j++) {
                    if (Math.hypot(d.poles.get(i).x - d.poles.get(j).x, d.poles.get(i).z - d.poles.get(j).z) < 7.0) {
                        say("опоры впритык: %d и %d (%d,%d)", j, i, d.poles.get(i).x, d.poles.get(i).z);
                        tight++;
                    }
                }
            }

            say("опоры: всего %d, стоят %d, места заняты %d, с проводом %d, самый длинный пролёт %.0f", d.poles.size(), up, gone, wired, worst);
            int[] l = com.mavmavcat.domkredit.grid.GridService.debugLamps(level);
            say("фонари: загружено %d, горят %d, ночь %s", l[0], l[1], level.getDayTime() % 24000L);
            if (d.poles.size() > 3) {
                com.mavmavcat.domkredit.grid.GridData.Pole p = d.poles.get(Math.min(d.poles.size() - 1, 6));
                look(level, new int[]{p.x - 40, p.z - 40, p.x + 40, p.z + 40}, p.y - 16, 30, 0, "audit_poles.png");
            }

            gridAt = Integer.MAX_VALUE;
            gridSince = System.currentTimeMillis();
            RoadNet.Node n = RoadNet.get(server).nodes.stream().filter(q -> q.type == RoadNet.POLICE).findFirst().orElse(null);
            if (n == null) {
                say("ПОЛИЦИЯ: площадки нет");
                done(server);
                return;
            }

            for (int dx = -48; dx <= 48; dx += 16) {
                for (int dz = -48; dz <= 48; dz += 16) {
                    RoadService.buildAround(server, n.x + dx, n.z + dz);
                }
            }
        }
    }

    /** Участок полиции: встал ли, по всем ли этажам можно пройти, дошла ли дорожка. */
    private static void police(MinecraftServer server) {
        com.mavmavcat.domkredit.law.LawData d = com.mavmavcat.domkredit.law.LawData.get(server);
        if (d.house == 2 || com.mavmavcat.domkredit.law.PoliceHouse.ready(server)) {
            for (String l : com.mavmavcat.domkredit.law.CampusPlan.check()) {
                say("СУД чертёж: %s", l);
            }

            for (String l : com.mavmavcat.domkredit.law.PoliceStation.check()) {
                say("ПОЛИЦИЯ чертёж: %s", l);
            }

            RoadNet.Node n = RoadNet.get(server).nodes.stream().filter(q -> q.type == RoadNet.POLICE).findFirst().orElseThrow();
            say("ПОЛИЦИЯ: %s; площадка (%d,%d,%d), будка (%d,%d,%d)", com.mavmavcat.domkredit.law.PoliceHouse.debugBuild(server), n.x, n.y, n.z, n.fx, n.fy, n.fz);
            int[] b = {n.x - 38, n.z - 38, n.x + 38, n.z + 38};
            for (int s = 0; s < 4; s++) {
                look(server.overworld(), b, n.y - 8, 32, s, "audit_police" + s + ".png");
            }

            done(server);
        } else if (System.currentTimeMillis() - gridSince > 120000L) {
            say("ПОЛИЦИЯ НЕ ПОСТРОЕНА: %s", com.mavmavcat.domkredit.law.PoliceHouse.debugBuild(server));
            done(server);
        }
    }

    /** Вид на участок мира с одной из четырёх сторон, чуть сверху. */
    private static void look(ServerLevel level, int[] b, int y0, int h, int side, String file) {
        int k = 7;
        int na = (side % 2 == 0 ? b[2] - b[0] : b[3] - b[1]) + 1;
        int nw = (side % 2 == 0 ? b[3] - b[1] : b[2] - b[0]) + 1;
        BufferedImage im = new BufferedImage(na * k, nw * 3 + h * k + 40, BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < nw; i++) {
            for (int j = 0; j < na; j++) {
                int x;
                int z;
                if (side == 0) {
                    x = b[2] - j;
                    z = b[3] - i;
                } else if (side == 2) {
                    x = b[0] + j;
                    z = b[1] + i;
                } else if (side == 1) {
                    x = b[0] + i;
                    z = b[3] - j;
                } else {
                    x = b[2] - i;
                    z = b[1] + j;
                }

                LevelChunk c = level.getChunk(x >> 4, z >> 4);
                for (int y = 0; y < h; y++) {
                    BlockPos p = new BlockPos(x, y0 + y, z);
                    BlockState s = c.getBlockState(p);
                    MapColor mc = s.getMapColor(level, p);
                    boolean glass = s.getSoundType().equals(net.minecraft.world.level.block.SoundType.GLASS);
                    if (s.isAir() || mc == MapColor.NONE && !glass && !s.is(Blocks.IRON_BARS) && !s.is(Blocks.IRON_CHAIN)) {
                        continue;
                    }

                    int rgb = mc == MapColor.NONE ? (glass ? 0xA8D8F0 : 0x909090) : mc.col;
                    boolean thin = !s.isCollisionShapeFullBlock(level, p);
                    int py = 20 + i * 3 + (h - y) * k;
                    for (int dx = 0; dx < k; dx++) {
                        for (int dy = -3; dy < k; dy++) {
                            if (s.is(Blocks.IRON_BARS) && (dx + dy & 1) != 0) {
                                continue;
                            }

                            double f = dy < 0 ? 1.0 : (thin ? 0.86 : 0.72);
                            if (dy == k - 1 || dx == 0 && dy >= 0) {
                                f -= 0.1;
                            }

                            int col = (int)((rgb >> 16 & 255) * f) << 16 | (int)((rgb >> 8 & 255) * f) << 8 | (int)((rgb & 255) * f);
                            if (py + dy >= 0 && py + dy < im.getHeight()) {
                                im.setRGB(j * k + dx, py + dy, col);
                            }
                        }
                    }
                }
            }
        }

        try {
            javax.imageio.ImageIO.write(im, "png", new File(file));
        } catch (java.io.IOException e) {
            say("вид не записан: %s", e);
        }
    }

    private static int roadEdge;
    private static int roadAt;
    private static final int[] ROAD = new int[12];
    private static final String[] ROAD_NAMES = {"точек", "дыр в полотне", "ступенек", "над дорогой мешает", "жидкость", "обрыв у обочины", "стена у обочины", "песок над дорогой", "полотно висит", "предметы", "чанк не построен", "обрыв за оградой"};
    private static final java.util.Map<String, Integer> ROAD_SAID = new java.util.HashMap<>();

    /** Вся сеть дорог настоящими блоками: каждая точка по всей ширине, ступеньки, что торчит над асфальтом, ямы у обочин. */
    private static void roads(MinecraftServer server) {
        RoadNet net = RoadNet.get(server);
        ServerLevel level = server.overworld();
        if (!RoadService.indexed()) {
            return;
        }

        long until = System.nanoTime() + 2_000_000_000L;
        while (System.nanoTime() < until) {
            if (roadEdge >= net.edges.size()) {
                StringBuilder b = new StringBuilder();
                for (int i = 0; i < ROAD_NAMES.length; i++) {
                    b.append(i == 0 ? "" : ", ").append(ROAD_NAMES[i]).append(' ').append(ROAD[i]);
                }

                say("ВСЕ ДОРОГИ: %s", b);
                done(server);
                return;
            }

            RoadNet.Edge e = net.edges.get(roadEdge);
            if (roadAt >= e.n()) {
                roadEdge++;
                roadAt = 0;
                continue;
            }

            int i0 = roadAt;
            roadAt += 12;
            boolean mine = false;
            for (int i = i0; i < Math.min(e.n(), i0 + 12); i++) {
                mine |= e.kind[i] != 3;
            }

            if (!mine) {
                continue;
            }

            int m = Math.min(e.n() - 1, i0 + 6);
            int mx = (int)Math.floor(e.xs[m]);
            int mz = (int)Math.floor(e.zs[m]);
            RoadService.buildAround(server, mx, mz);
            if (RailService.near(mx, mz)) {
                // как в игре: сначала дороги, поверх — путь со своими переездами и трассой
                for (int dx = -16; dx <= 16; dx += 16) {
                    for (int dz = -16; dz <= 16; dz += 16) {
                        RoadService.buildAround(server, mx + dx, mz + dz);
                    }
                }

                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        RailService.debugBuildChunk(server, (mx >> 4) + dx, (mz >> 4) + dz);
                    }
                }
            }

            for (int i = i0; i < Math.min(e.n(), i0 + 12); i++) {
                point(level, net, e, i);
            }
        }

        if (server.getTickCount() % 8 == 0) {
            say("дороги: %d из %d, точек %d", roadEdge, net.edges.size(), ROAD[0]);
        }
    }

    private static void fault(int kind, RoadNet net, RoadNet.Edge e, int i, String more) {
        ROAD[kind]++;
        // подряд идущие точки одной беды — одна строка
        int n = ROAD_SAID.merge(kind + ":" + e.id + ":" + i / 40, 1, Integer::sum);
        if (n <= (kind == 1 ? 4 : 1) && ROAD_SAID.size() < 900) {
            say("  %s: %s вид %d высота %.1f %s", ROAD_NAMES[kind], where(net, e, i), e.kind[i], e.top(i), more);
        }
    }

    /** Верх полотна в половинках блока рядом с высотой top или MIN_VALUE. */
    private static int deck(ServerLevel level, int x, int z, double top) {
        for (int y = (int)Math.floor(top) + 1; y >= (int)Math.floor(top) - 2; y--) {
            BlockState s = level.getBlockState(new BlockPos(x, y, z));
            if (com.mavmavcat.domkredit.road.RoadBuilder.asphalt(s)) {
                return s.getBlock() instanceof net.minecraft.world.level.block.SlabBlock ? 2 * y + 1 : 2 * y + 2;
            }
        }

        return Integer.MIN_VALUE;
    }

    /** Настил переезда: твёрдый верх рядом с высотой дороги и свободно над ним. */
    private static boolean crossed(ServerLevel level, int x, int z, double top) {
        for (int y = (int)Math.floor(top) + 1; y >= (int)Math.floor(top) - 2; y--) {
            BlockPos q = new BlockPos(x, y, z);
            if (level.getBlockState(q).blocksMotion()) {
                return !level.getBlockState(q.above()).blocksMotion() && !level.getBlockState(q.above(2)).blocksMotion();
            }
        }

        return false;
    }

    /** Точка трассы до границы настоящими блоками: полотно по всей ширине, ступеньки, что мешает проехать. */
    private static void highway(ServerLevel level, RoadNet net, RoadNet.Edge e, int i) {
        ROAD[0]++;
        float[] d = e.dir(i);
        double top = e.top(i);
        for (double o = -3.0; o <= 3.0; o += 0.5) {
            int x = (int)Math.floor(e.xs[i] - d[1] * o);
            int z = (int)Math.floor(e.zs[i] + d[0] * o);
            // асфальт — клетки, чья середина не дальше 3,5 от оси; крайние точки попадают и на обочину
            double side = Math.abs(-(x + 0.5 - e.xs[i]) * d[1] + (z + 0.5 - e.zs[i]) * d[0]);
            if (side > 3.3 || !RailService.debugBuilt(level.getServer(), x >> 4, z >> 4)) {
                continue;
            }

            int t = deck(level, x, z, top);
            if (t == Integer.MIN_VALUE) {
                fault(1, net, e, i, String.format(Locale.ROOT, "сбоку %.1f, %d,%d снизу вверх:%s", o, x, z, column(level, x, z, (int)Math.floor(top) - 3, (int)Math.floor(top) + 3)));
                continue;
            }

            int feet = Math.floorDiv(t, 2);
            for (int y = feet; y <= feet + 3; y++) {
                BlockState s = level.getBlockState(new BlockPos(x, y, z));
                if (!s.getFluidState().isEmpty()) {
                    fault(4, net, e, i, String.format(Locale.ROOT, "сбоку %.1f", o));
                    break;
                }

                if (y * 2 >= t && s.blocksMotion()) {
                    fault(3, net, e, i, String.format(Locale.ROOT, "сбоку %.1f, %d,%d,%d: %s", o, x, y, z, s.getBlock().getName().getString()));
                    break;
                }
            }

            // ступенька — между соседними клетками по ходу дороги
            for (int k = 0; k < 2; k++) {
                int nx = x + (k == 0 ? 1 : 0);
                int nz = z + (k == 1 ? 1 : 0);
                double[] at = new double[]{(nx + 0.5 - e.xs[i]) * d[0] + (nz + 0.5 - e.zs[i]) * d[1], -(nx + 0.5 - e.xs[i]) * d[1] + (nz + 0.5 - e.zs[i]) * d[0]};
                int u = Math.abs(at[1]) > 3.0 ? Integer.MIN_VALUE : deck(level, nx, nz, top);
                if (u != Integer.MIN_VALUE && Math.abs(u - t) > 1) {
                    fault(2, net, e, i, String.format(Locale.ROOT, "сбоку %.1f, %d,%d → %d,%d перепад %.1f", o, x, z, nx, nz, (u - t) / 2.0));
                }
            }
        }
    }

    private static void point(ServerLevel level, RoadNet net, RoadNet.Edge e, int i) {
        if (e.kind[i] == 3 || Math.hypot(e.xs[i] - net.hubX, e.zs[i] - net.hubZ) < 16.0) {
            return;
        }

        ROAD[0]++;
        float[] d = e.dir(i);
        double half = e.width() / 2.0;
        double top = e.top(i);
        for (double o = -half + 0.5; o <= half - 0.45; o += 0.5) {
            int x = (int)Math.floor(e.xs[i] - d[1] * o);
            int z = (int)Math.floor(e.zs[i] + d[0] * o);
            int t = deck(level, x, z, top);
            if (t == Integer.MIN_VALUE && !RoadService.debugBuilt(level.getServer(), x, z)) {
                fault(10, net, e, i, RoadService.debugWork(level, x, z));
                continue;
            }

            if (t == Integer.MIN_VALUE && RailService.crossing(x, z) && crossed(level, x, z, top)) {
                continue;
            }

            if (t == Integer.MIN_VALUE) {
                BlockPos q = new BlockPos(x, (int)Math.floor(top) - 1, z);
                fault(1, net, e, i, String.format(Locale.ROOT, "сбоку %.1f, там %s над ним %s%s%s%s", o, level.getBlockState(q).getBlock(), level.getBlockState(q.above()).getBlock(),
                    com.mavmavcat.domkredit.road.Zones.protectedAt(x, q.getY(), z) ? " зона" : "", MetroService.guarded(x, q.getY(), z) ? " метро" : "",
                    RailService.railGuard(x, q.getY(), z) ? " путь" : "")
                    + com.mavmavcat.domkredit.road.RoadBuilder.debugWhy(level, RoadService.houseBoxes(level.getServer()), x, z, top) + " " + x + "," + z + rail(x, z)
                    + " снизу вверх:" + column(level, x, z, (int)Math.floor(top) - 5, (int)Math.floor(top) + 3) + " план " + (RoadService.footprint(x, z) >> 2) / 2.0
                    + " роль " + (RoadService.footprint(x, z) & 3));
                continue;
            }

            int feet = Math.floorDiv(t, 2);
            boolean wet = false;
            boolean stop = false;
            for (int y = feet; y <= feet + 3; y++) {
                BlockState s = level.getBlockState(new BlockPos(x, y, z));
                wet |= !s.getFluidState().isEmpty();
                stop |= y * 2 >= t && s.blocksMotion() && !(s.getBlock() instanceof net.minecraft.world.level.block.LeavesBlock && y > feet + 2);
            }

            if (wet) {
                fault(4, net, e, i, String.format(Locale.ROOT, "сбоку %.1f", o));
            }

            if (stop && Math.abs(o) <= half - 0.9) {
                StringBuilder b = new StringBuilder();
                for (int y = feet; y <= feet + 3; y++) {
                    b.append(' ').append(level.getBlockState(new BlockPos(x, y, z)).getBlock().getName().getString());
                }

                fault(3, net, e, i, String.format(Locale.ROOT, "сбоку %.1f:%s", o, b));
            }

            for (int y = feet + 4; y < feet + 24; y++) {
                if (level.getBlockState(new BlockPos(x, y, z)).getBlock() instanceof net.minecraft.world.level.block.FallingBlock && level.getBlockState(new BlockPos(x, y - 1, z)).isAir()) {
                    fault(7, net, e, i, "");
                    break;
                }
            }

            if (Math.abs(o) < 0.3) {
                if (i + 1 < e.n()) {
                    int u = deck(level, (int)Math.floor(e.xs[i + 1]), (int)Math.floor(e.zs[i + 1]), e.top(i + 1));
                    // наискосок через угол — две ступени по полблока подряд: это обычный уклон
                    boolean corner = (int)Math.floor(e.xs[i + 1]) != x && (int)Math.floor(e.zs[i + 1]) != z;
                    if (u != Integer.MIN_VALUE && Math.abs(u - t) > (corner ? 2 : 1)) {
                        fault(2, net, e, i, String.format(Locale.ROOT, "перепад %.1f, по плану %.1f", (u - t) / 2.0, e.top(i + 1) - top));
                    }
                }

                BlockState under = level.getBlockState(new BlockPos(x, Math.floorDiv(t - 1, 2) - 1, z));
                if (e.kind[i] == 0 && !under.blocksMotion()) {
                    fault(8, net, e, i, "снизу " + under.getBlock().getName().getString());
                }
            }
        }

        // обочина: на земле рядом с дорогой не должно быть ни ямы, ни стены
        if (e.kind[i] == 0 && i > 14 && i < e.n() - 15) {
            for (int side = -1; side <= 1; side += 2) {
                int worst = 0;
                int wall = 0;
                String deep = "";
                String high = "";
                for (double o = half + 1.5; o <= half + 4.5; o++) {
                    int x = (int)Math.floor(e.xs[i] - d[1] * o * side);
                    int z = (int)Math.floor(e.zs[i] + d[0] * o * side);
                    int foot = RoadService.footprint(x, z);
                    if (foot >= 0 && (foot & 3) == 0) {
                        break;
                    }

                    int y = (int)Math.floor(top) + 12;
                    while (y > top - 24 && !firm(level, x, y, z)) {
                        y--;
                    }

                    int drop = (int)Math.floor(top) - 1 - y;
                    boolean water = !level.getBlockState(new BlockPos(x, y + 1, z)).getFluidState().isEmpty();
                    if (!water && drop > worst && drop > 6) {
                        deep = String.format(Locale.ROOT, " отступ %.0f, %d,%d сверху вниз:%s, план %d%s%s", o - half, x, z, column(level, x, z, (int)Math.floor(top), (int)Math.floor(top) - 24),
                            foot, com.mavmavcat.domkredit.road.RoadBuilder.debugWhy(level, RoadService.houseBoxes(level.getServer()), x, z, y + 2),
                            com.mavmavcat.domkredit.road.RoadBuilder.debugCell(net, x, z));
                    }

                    worst = Math.max(worst, water ? 0 : drop);
                    wall = o < half + 2.0 ? -drop : (o < half + 3.0 ? Math.min(wall, -drop) : wall);
                    if (o >= half + 2.0 && o < half + 3.0 && wall > 4) {
                        high = String.format(Locale.ROOT, " %d,%d снизу вверх:%s%s", x, z, column(level, x, z, (int)Math.floor(top) - 2, (int)Math.floor(top) + 10),
                            com.mavmavcat.domkredit.road.RoadBuilder.debugWhy(level, RoadService.houseBoxes(level.getServer()), x, z, top));
                    }
                }

                boolean fence = false;
                for (double o = half - 1.0; o <= half + 5.0; o += 0.5) {
                    int x = (int)Math.floor(e.xs[i] - d[1] * o * side);
                    int z = (int)Math.floor(e.zs[i] + d[0] * o * side);
                    for (int y = (int)Math.floor(top) - 1; y <= top + 1; y++) {
                        BlockState b = level.getBlockState(new BlockPos(x, y, z));
                        fence |= b.is(Blocks.STONE_BRICK_WALL) || b.is(Blocks.GLASS_PANE) || b.is(Blocks.POLISHED_ANDESITE);
                    }
                }

                // между дорогой и обрывом осталась стенка холма в два блока и выше — туда не съехать и не шагнуть
                for (double o = half; o <= half + 6.0 && !fence; o += 0.5) {
                    BlockPos b = BlockPos.containing(e.xs[i] - d[1] * o * side, Math.floor(top) + 1.0, e.zs[i] + d[0] * o * side);
                    fence = com.mavmavcat.domkredit.rail.RailBuilder.firm(level.getBlockState(b)) && com.mavmavcat.domkredit.rail.RailBuilder.firm(level.getBlockState(b.below()));
                }

                if (worst > 6 && fence) {
                    ROAD[11]++;
                } else if (worst > 6) {
                    fault(5, net, e, i, String.format(Locale.ROOT, "сторона %d глубина %d%s", side, worst, deep));
                }

                if (wall > 4) {
                    fault(6, net, e, i, String.format(Locale.ROOT, "сторона %d высота %d%s", side, wall, high));
                }
            }
        }
    }

    /** Столбик блоков от from до to: подряд одинаковые — одним словом. */
    private static String column(ServerLevel level, int x, int z, int from, int to) {
        StringBuilder b = new StringBuilder();
        String was = "";
        int run = 0;
        int step = from <= to ? 1 : -1;
        for (int y = from; y != to + step; y += step) {
            String s = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(new BlockPos(x, y, z)).getBlock()).getPath();
            if (s.equals(was)) {
                run++;
                continue;
            }

            if (run > 1) {
                b.append('×').append(run);
            }

            b.append(' ').append(s);
            was = s;
            run = 1;
        }

        return run > 1 ? b.append('×').append(run).toString() : b.toString();
    }

    private static boolean firm(ServerLevel level, int x, int y, int z) {
        BlockState s = level.getBlockState(new BlockPos(x, y, z));
        return s.blocksMotion() && !s.is(Blocks.STONE_BRICK_WALL) && !s.is(com.mavmavcat.domkredit.ModBlocks.STREET_LAMP) && !s.is(Blocks.REDSTONE_LAMP) && !s.is(Blocks.DAYLIGHT_DETECTOR) && !s.is(net.minecraft.tags.BlockTags.LOGS) && !s.is(net.minecraft.tags.BlockTags.LEAVES);
    }

    private static final List<double[]> WAY = new ArrayList<>();
    private static int way;

    /**
     * Трасса до границы: у домашнего вокзала, у КПП и на въезде в Штайнбург сначала строятся дороги, поверх — путь
     * (так же, как в игре), потом смотрим, что на всех дорогах в этих местах есть полотно.
     */
    private static void border(MinecraftServer server) {
        var r = RailService.line().route;
        if (WAY.isEmpty()) {
            double kpp = com.mavmavcat.domkredit.rail.RailRoad.border(r);
            List<double[]> parts = MODE == 6 ? com.mavmavcat.domkredit.rail.RailSpans.debugPlaces()
                : List.of(new double[]{0.0, 420.0}, new double[]{kpp - 160.0, kpp + 160.0}, new double[]{r.length - 420.0, r.length - 200.0});
            for (double[] s : parts) {
                say("  смотрим путь %.0f…%.0f", s[0], s[1]);
                for (double q = s[0]; q <= s[1]; q += 14.0) {
                    WAY.add(r.at(Math.max(0.0, Math.min(r.length, q))));
                }
            }
        }

        long until = System.nanoTime() + 3_000_000_000L;
        while (way < WAY.size() && System.nanoTime() < until) {
            double[] c = WAY.get(way++);
            int cx = (int)Math.floor(c[0]) >> 4;
            int cz = (int)Math.floor(c[2]) >> 4;
            RoadService.buildAround(server, (int)c[0], (int)c[2]);
            for (int dx = -4; dx <= 4; dx++) {
                for (int dz = -4; dz <= 4; dz++) {
                    RailService.debugBuildChunk(server, cx + dx, cz + dz);
                }
            }
        }

        if (way < WAY.size()) {
            say("трасса: участок %d из %d", way, WAY.size());
            return;
        }

        ServerLevel level = server.overworld();
        RoadNet net = RoadNet.get(server);
        int n = 0;
        int miss = 0;
        int low = 0;
        for (RoadNet.Edge e : net.edges) {
            int run = 0;
            for (int i = 0; i <= e.n(); i++) {
                boolean gap = false;
                if (i < e.n() && (e.kind[i] == 0 || e.kind[i] == 3)) {
                    int x = (int)Math.floor(e.xs[i]);
                    int z = (int)Math.floor(e.zs[i]);
                    if (RailService.debugBuilt(server, x >> 4, z >> 4) && (e.kind[i] == 3 || net.built.contains(ChunkPos.asLong(x >> 4, z >> 4)))) {
                        n++;
                        gap = !surface(level, x, z, e.top(i));
                        if (e.kind[i] == 3) {
                            highway(level, net, e, i);
                        }

                        if (MODE == 6 && !gap && e.kind[i] == 0) {
                            for (int h = 1; h <= 5; h++) {
                                if (level.getBlockState(new BlockPos(x, (int)Math.floor(e.top(i)) + h, z)).blocksMotion()) {
                                    low++;
                                    break;
                                }
                            }
                        }
                    }
                }

                if (gap) {
                    miss++;
                    run++;
                } else if (run > 0) {
                    int k = i - 1;
                    BlockPos q = BlockPos.containing(e.xs[k], e.top(k) - 0.75, e.zs[k]);
                    say("  нет полотна %d бл, вид %d: %s высота %.1f, там %s%s", run, e.kind[k], where(net, e, k), e.top(k), level.getBlockState(q).getBlock(),
                        RailService.debugAt(q.getX(), q.getZ()));
                    if (MODE == 6) {
                        StringBuilder b = new StringBuilder();
                        for (int m = Math.max(0, i - run - 8); m < Math.min(e.n(), i + 8); m++) {
                            int x = (int)Math.floor(e.xs[m]);
                            int z = (int)Math.floor(e.zs[m]);
                            int y = (int)Math.floor(e.top(m)) - 1;
                            b.append(String.format(Locale.ROOT, " [%d: %.1f,%.1f в%.1f%s%s%s %s]", m, e.xs[m], e.zs[m], e.top(m), RailService.railGuard(x, y, z) ? " путь" : "",
                                MetroService.guarded(x, y, z) ? " метро" : "", com.mavmavcat.domkredit.road.Zones.protectedAt(x, y, z) ? " зона" : "",
                                level.getBlockState(new BlockPos(x, y, z)).getBlock().getName().getString()));
                        }

                        say("   %s", b);
                    }

                    run = 0;
                }
            }
        }

        say("ТРАССА точек %d, без полотна %d", n, miss);
        say("ТРАССА по всей ширине: точек %d, дыр %d, ступенек %d, над дорогой мешает %d, жидкость %d", ROAD[0], ROAD[1], ROAD[2], ROAD[3], ROAD[4]);
        if (MODE == 6) {
            say("НАД ДОРОГОЙ низко (меньше 5 блоков) %d", low);
            viaducts(server, r);
            floating(server, r);
        }

        done(server);
    }

    /** Деревья в воздухе вдоль пути: ни одно бревно не стоит на земле. Только там, где построены и все соседние чанки. */
    private static void floating(MinecraftServer server, com.mavmavcat.domkredit.rail.RailRoute r) {
        ServerLevel level = server.overworld();
        it.unimi.dsi.fastutil.longs.LongOpenHashSet chunks = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
        for (int k = 0; k < r.n; k += 4) {
            double[] f = r.dir(k);
            for (int v = -90; v <= 90; v += 8) {
                int cx = (int)Math.floor(r.x[k] - f[1] * v) >> 4;
                int cz = (int)Math.floor(r.z[k] + f[0] * v) >> 4;
                boolean all = true;
                for (int d = 0; d < 9 && all; d++) {
                    int qx = cx + d % 3 - 1;
                    int qz = cz + d / 3 - 1;
                    all = RailService.debugBuilt(server, qx, qz) || !RailService.corridorChunk(ChunkPos.asLong(qx, qz)) && level.getChunkSource().getChunkNow(qx, qz) != null;
                }

                if (all && RailService.debugBuilt(server, cx, cz)) {
                    chunks.add(ChunkPos.asLong(cx, cz));
                }
            }
        }

        java.util.Set<BlockPos> seen = new java.util.HashSet<>();
        int trees = 0;
        int bad = 0;
        String at = "";
        for (long c : chunks) {
            LevelChunk ch = level.getChunk(ChunkPos.getX(c), ChunkPos.getZ(c));
            for (int i = 0; i < 256; i++) {
                int x = (ChunkPos.getX(c) << 4) + (i & 15);
                int z = (ChunkPos.getZ(c) << 4) + (i >> 4);
                int top = ch.getHeight(Types.MOTION_BLOCKING, x, z);
                for (int y = top; y > top - 30; y--) {
                    BlockPos p = new BlockPos(x, y, z);
                    if (!ch.getBlockState(p).is(net.minecraft.tags.BlockTags.LOGS) || !seen.add(p)) {
                        continue;
                    }

                    java.util.ArrayDeque<BlockPos> q = new java.util.ArrayDeque<>(List.of(p));
                    boolean rooted = false;
                    int n = 0;
                    while (!q.isEmpty() && n < 3000) {
                        BlockPos b = q.poll();
                        n++;
                        BlockState below = level.getBlockState(b.below());
                        rooted |= below.blocksMotion() && !below.is(net.minecraft.tags.BlockTags.LOGS) && !below.is(net.minecraft.tags.BlockTags.LEAVES);
                        for (BlockPos o : BlockPos.betweenClosed(b.offset(-1, -1, -1), b.offset(1, 1, 1))) {
                            if (level.getBlockState(o).is(net.minecraft.tags.BlockTags.LOGS) && seen.add(o.immutable())) {
                                q.add(o.immutable());
                            }
                        }
                    }

                    trees++;
                    if (!rooted) {
                        bad++;
                        at += bad <= 12 ? " " + p.toShortString() + " x" + n + RailService.debugAt(x, z) + ";" : "";
                        if (bad <= 40) {
                            StringBuilder b = new StringBuilder();
                            for (int q2 = y + 3; q2 > y - 60; q2--) {
                                BlockState st = level.getBlockState(new BlockPos(x, q2, z));
                                b.append(st.isAir() ? "." : st.is(net.minecraft.tags.BlockTags.LOGS) ? "L" : st.is(net.minecraft.tags.BlockTags.LEAVES) ? "l" : st.blocksMotion() ? "#" : "~");
                                if (st.blocksMotion() && !st.is(net.minecraft.tags.BlockTags.LOGS) && !st.is(net.minecraft.tags.BlockTags.LEAVES)) {
                                    break;
                                }
                            }

                            com.mavmavcat.domkredit.road.RoadBuilder.Painter pt = new com.mavmavcat.domkredit.road.RoadBuilder.Painter(level, x >> 4 << 4, z >> 4 << 4, (x >> 4 << 4) + 15, (z >> 4 << 4) + 15, List.of());
                            say("   дерево %s x%d %s столб %s чужое %b дорога %d", p.toShortString(), n, level.getBlockState(p).getBlock().getName().getString(), b, pt.forbidden(x, y, z),
                                RoadService.footprint(x, z));
                        }
                    }
                }
            }
        }

        say("ДЕРЕВЬЯ у пути: %d, висят в воздухе %d%s", trees, bad, at);
    }

    /** Виадуки в настоящих блоках: полотно без дыр, габарит свободен, нет земли в воздухе и стен воды. */
    private static void viaducts(MinecraftServer server, com.mavmavcat.domkredit.rail.RailRoute r) {
        ServerLevel level = server.overworld();
        int n = 0;
        int hole = 0;
        int block = 0;
        int dirt = 0;
        int wall = 0;
        int high = 0;
        int piers = 0;
        int hang = 0;
        int gap = 0;
        int maxGap = 0;
        String[] at = new String[]{"", "", "", "", ""};
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int k = 0; k < r.n; k++) {
            if (!com.mavmavcat.domkredit.rail.RailSpans.debugOn(k) || !RailService.debugBuilt(server, (int)Math.floor(r.x[k]) >> 4, (int)Math.floor(r.z[k]) >> 4)) {
                continue;
            }

            double[] f = r.dir(k);
            int bed = (int)Math.floor(r.y[k]) - 1;
            gap++;
            maxGap = Math.max(maxGap, gap);
            if (com.mavmavcat.domkredit.rail.RailSpans.debugPier(k) < 0.8) {
                piers++;
                int y = bed - 2;
                while (y > bed - 200 && (level.getBlockState(p.set((int)Math.floor(r.x[k]), y, (int)Math.floor(r.z[k]))).is(Blocks.STONE_BRICKS) || level.getBlockState(p).is(Blocks.CHISELED_STONE_BRICKS))) {
                    y--;
                }

                gap = 0;
                if (!level.getBlockState(p).blocksMotion()) {
                    hang++;
                    at[4] += String.format(Locale.ROOT, " опора с=%d до %d, путь %d, там %s, дно %d;", k, y, bed, level.getBlockState(p).getBlock(), level.getHeight(Types.OCEAN_FLOOR, p.getX(), p.getZ()));
                }
            }

            for (int v = -60; v <= 60; v++) {
                int x = (int)Math.floor(r.x[k] - f[1] * v);
                int z = (int)Math.floor(r.z[k] + f[0] * v);
                if (!RailService.debugBuilt(server, x >> 4, z >> 4)) {
                    continue;
                }

                if (Math.abs(v) <= 4) {
                    n++;
                    if (!level.getBlockState(p.set(x, bed, z)).blocksMotion() && !level.getBlockState(p.set(x, bed - 1, z)).blocksMotion()) {
                        hole++;
                        at[0] += String.format(Locale.ROOT, " дыра %d,%d,%d", x, bed, z);
                    }

                    for (int h = 2; h <= 6; h++) {
                        if (level.getBlockState(p.set(x, bed + h, z)).blocksMotion()) {
                            block++;
                            at[1] += String.format(Locale.ROOT, " %s %d,%d,%d", level.getBlockState(p).getBlock(), x, bed + h, z);
                        }
                    }
                }

                int g = level.getHeight(Types.OCEAN_FLOOR, x, z);
                if (v == 20) {
                    high = Math.max(high, bed - g);
                }

                for (int y = bed + 12; y > bed - 70; y--) {
                    BlockState s = level.getBlockState(p.set(x, y, z));
                    boolean soil = s.is(Blocks.DIRT) || s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.COARSE_DIRT);
                    if (soil && level.getBlockState(p.set(x, y - 1, z)).isAir() && level.getBlockState(p.set(x, y - 2, z)).isAir()) {
                        dirt++;
                        at[2] += dirt % 97 == 1 ? String.format(Locale.ROOT, " земля %d,%d,%d с=%d в=%d путь %d мост %d", x, y, z, k, v, bed, com.mavmavcat.domkredit.rail.RailSpans.debugInto(k)) : "";
                    }
                }

                if (level.getBlockState(p.set(x, 62, z)).is(Blocks.WATER)) {
                    for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                        if (level.getBlockState(new BlockPos(x + d.getStepX(), 62, z + d.getStepZ())).isAir()) {
                            wall++;
                            at[3] += wall % 97 == 1 || wall < 9 ? String.format(Locale.ROOT, " вода %d,62,%d с=%d в=%d", x, z, k, v) : "";
                        }
                    }
                }
            }
        }

        say("ВИАДУКИ %s; полотна %d, дыр %d, помех поезду %d, земля в воздухе %d, стены воды %d, высота над землёй до %d%s",
            com.mavmavcat.domkredit.rail.RailSpans.describe(), n, hole, block, dirt, wall, high, "");
        say("  опор %d, не достают до дна %d, самый длинный пролёт %d", piers, hang, maxGap);
        for (String q : at) {
            say("  %s", q.length() > 400 ? q.substring(0, 400) : q);
        }
    }

    /**
     * Метро в настоящих блоках: проезжаем обе колеи вагоном и смотрим, не упирается ли он во что-нибудь; залы всех
     * станций построены по одному чертежу, поэтому сравниваем их между собой — лишний или пропавший блок виден сразу.
     */
    private static void metro(MinecraftServer server) {
        ServerLevel level = server.overworld();
        com.mavmavcat.domkredit.metro.MetroLine l = MetroService.line();
        for (int track = 0; track < 2; track++) {
            int hits = 0;
            int wet = 0;
            int n = 0;
            String at = "";
            for (double t = 0.0; t < l.tracks[track].period * 20.0; t += 1.0) {
                var p = l.pose(track, 0, 0, t);
                double r = Math.toRadians(p.yaw());
                n++;
                for (double side : new double[]{-1.1, 0.0, 1.1}) {
                    for (double h : new double[]{0.7, 1.7, 2.5}) {
                        BlockPos q = BlockPos.containing(p.x() + Math.cos(r) * side, p.y() + h, p.z() + Math.sin(r) * side);
                        level.getChunk(q);
                        BlockState s = level.getBlockState(q);
                        if (!s.getFluidState().isEmpty()) {
                            wet++;
                        }

                        if (!s.getCollisionShape(level, q).isEmpty()) {
                            hits++;
                            if (at.length() < 300) {
                                at += String.format(Locale.ROOT, " %s@%d,%d,%d", s.getBlock().getName().getString(), q.getX(), q.getY(), q.getZ());
                            }
                        }
                    }
                }
            }

            say("МЕТРО путь %d: точек %d, вагон задевает %d%s, воды в тоннеле %d", track, n, hits, at, wet);
        }

        int all = l.stations.length;
        int odd = 0;
        java.util.Map<String, Integer> who = new java.util.TreeMap<>();
        String ex = "";
        for (int j = -33; j <= 32; j++) {
            for (int i = -9; i <= 8; i++) {
                for (int y = -1; y <= 5; y++) {
                    int solid = 0;
                    boolean[] v = new boolean[all];
                    for (int k = 0; k < all; k++) {
                        var st = l.stations[k];
                        BlockPos q = new BlockPos(st.bx(j, st.mirror(i)), st.y0 + y, st.bz(j, st.mirror(i)));
                        level.getChunk(q);
                        v[k] = !level.getBlockState(q).getCollisionShape(level, q).isEmpty();
                        solid += v[k] ? 1 : 0;
                    }

                    for (int k = 0; k < all; k++) {
                        if (v[k] ? solid <= 2 : all - solid <= 2) {
                            odd++;
                            who.merge(l.stations[k].name, 1, Integer::sum);
                            if (ex.length() < 300) {
                                ex += String.format(" %s j%d i%d y%+d %s", l.stations[k].name, j, i, y, v[k] ? "лишний" : "нет блока");
                            }
                        }
                    }
                }
            }
        }

        say("МЕТРО залов %d, блоков не как у всех %d %s%s", all, odd, who, ex);
    }

    /** Косой вид на город: крыши и фасады, смотрящие на зрителя (side 1 — со стороны реки, −1 — со стороны путей). */
    private static void oblique(ServerLevel level, int side, String file) {
        int k = 6;
        int h = 46;
        int na = 257;
        int nw = 425;
        BufferedImage im = new BufferedImage(na * k, nw * 3 + h * k + 40, BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < nw; i++) {
            int w = side > 0 ? -104 + i : 320 - i;
            for (int j = 0; j < na; j++) {
                int a = side > 0 ? -128 + j : 128 - j;
                net.minecraft.world.phys.Vec3 v = com.mavmavcat.domkredit.rail.CityLife.point(a + 0.5, w + 0.5, 0.0);
                if (v == null) {
                    return;
                }

                BlockPos base = BlockPos.containing(v);
                LevelChunk c = level.getChunk(base.getX() >> 4, base.getZ() >> 4);
                for (int y = -2; y < h; y++) {
                    BlockPos p = base.above(y);
                    BlockState s = c.getBlockState(p);
                    MapColor mc = s.getMapColor(level, p);
                    if (s.isAir() || mc == MapColor.NONE && !s.getSoundType().equals(net.minecraft.world.level.block.SoundType.GLASS)) {
                        continue;
                    }

                    int rgb = mc == MapColor.NONE ? 0xA8D8F0 : mc.col;
                    int px = j * k;
                    int py = 20 + i * 3 + (h - y) * k;
                    boolean thin = !s.isCollisionShapeFullBlock(level, p);
                    for (int dx = 0; dx < k; dx++) {
                        for (int dy = -3; dy < k; dy++) {
                            double f = dy < 0 ? 1.0 : (thin ? 0.86 : 0.72);
                            if (dy == k - 1 || dx == 0 && dy >= 0) {
                                f -= 0.1;
                            }

                            int col = (int)((rgb >> 16 & 255) * f) << 16 | (int)((rgb >> 8 & 255) * f) << 8 | (int)((rgb & 255) * f);
                            if (py + dy >= 0 && py + dy < im.getHeight()) {
                                im.setRGB(px + dx, py + dy, col);
                            }
                        }
                    }
                }
            }
        }

        try {
            javax.imageio.ImageIO.write(im, "png", new File(file));
        } catch (java.io.IOException e) {
            say("вид не записан: %s", e);
        }
    }

    private static void done(MinecraftServer server) {
        finished = true;
        say("КОНЕЦ за %d с", (System.currentTimeMillis() - since) / 1000L);
        server.halt(false);
    }

    /** Место относительно путей: вдоль и поперёк. */
    private static String rail(int x, int z) {
        if (RailService.line() == null) {
            return "";
        }

        var r = RailService.line().route;
        int k = r.nearest(x + 0.5, z + 0.5, -1, 0);
        double[] c = r.at(k);
        double[] f = r.dir(k);
        double dx = x + 0.5 - c[0];
        double dz = z + 0.5 - c[2];
        return String.format(Locale.ROOT, " [путь: вдоль %.1f, поперёк %.1f, вокзал %.1f]", k + dx * f[0] + dz * f[1], -dx * f[1] + dz * f[0], r.stops[0].s());
    }

    /** Где полотну не дадут лечь: чужая охраняемая зона, метро или путь. По всей ширине всех дорог. */
    private static void blocked(RoadNet net) {
        int[] n = new int[3];
        String[] ex = new String[]{"", "", ""};
        it.unimi.dsi.fastutil.longs.LongOpenHashSet seen = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
        for (RoadNet.Edge e : net.edges) {
            double half = e.width() / 2.0 - 0.5;
            for (int i = 0; i < e.n(); i++) {
                if (e.kind[i] != 0) {
                    continue;
                }

                float[] d = e.dir(i);
                for (double o = -half; o <= half + 1.0E-6; o += 0.5) {
                    int x = (int)Math.floor(e.xs[i] - d[1] * o);
                    int z = (int)Math.floor(e.zs[i] + d[0] * o);
                    if (!seen.add(BlockPos.asLong(x, 0, z)) || RailService.crossing(x, z)) {
                        continue;
                    }

                    int y = (int)Math.floor(e.top(i)) - 1;
                    int why = com.mavmavcat.domkredit.road.Zones.protectedAt(x, y, z) ? 0 : (MetroService.guarded(x, y, z) ? 1 : (RailService.railGuard(x, y, z) ? 2 : -1));
                    if (why >= 0) {
                        n[why]++;
                        if (ex[why].isEmpty()) {
                            ex[why] = ", например " + x + "," + z + " " + where(net, e, i) + rail(x, z) + (why == 1 ? " " + MetroService.debugGuard(x, z) + " высота дороги " + (y + 1) : "");
                        }
                    }
                }
            }
        }

        say("ПОЛОТНО не ляжет: зоны %d%s; метро %d%s; путь %d%s", n[0], ex[0], n[1], ex[1], n[2], ex[2]);
    }

    /** Все ли деревни и храмы увидел проект: полный поиск против быстрого (там, где идут дороги). */
    private static void zones(MinecraftServer server, RoadNet net) {
        int far = com.mavmavcat.domkredit.road.RoadConfig.get().radius + 500;
        long t0 = System.nanoTime();
        List<int[]> fast = com.mavmavcat.domkredit.road.Zones.find(server.overworld(), net.hubX, net.hubZ, far);
        long t1 = System.nanoTime();
        com.mavmavcat.domkredit.road.Zones.exact = true;
        List<int[]> full = com.mavmavcat.domkredit.road.Zones.find(server.overworld(), net.hubX, net.hubZ, far);
        com.mavmavcat.domkredit.road.Zones.exact = false;
        long t2 = System.nanoTime();
        int missed = 0;
        for (int[] a : full) {
            if (fast.stream().noneMatch(b -> java.util.Arrays.equals(a, b))) {
                missed++;
                say("  ЗОНА ПРОПУЩЕНА: вид %d, %d,%d – %d,%d", a[4], a[0], a[1], a[2], a[3]);
            }
        }

        say("ЗОНЫ всего %d, быстрый поиск пропустил %d; быстро %d мс, полностью %d мс", full.size(), missed, (t1 - t0) / 1000000L, (t2 - t1) / 1000000L);
    }

    private static void plan(MinecraftServer server, RoadNet net, MetroNet m, RailNet r) {
        long seed = server.overworld().getSeed();
        say("сид %d: дорог %d, узлов %d, знаков %d, время плана %d с", seed, net.edges.size(), net.nodes.size(), net.signs.size(), (System.currentTimeMillis() - since) / 1000L);
        if (MODE == 1) {
            zones(server, net);
        }

        List<String> p = RoadJoints.problems(net);
        say("СТЫКИ нестыковок %d", p.size());
        for (String s : p.subList(0, Math.min(12, p.size()))) {
            say("  %s", s);
        }

        RoadTerrain t = new RoadTerrain(server.overworld());
        say("ВЫСОТЫ %s", t.debugCompare(400));
        int high = 0;
        int deep = 0;
        double worstUp = 0.0;
        double worstDown = 0.0;
        String upAt = "";
        String downAt = "";
        int total = 0;
        for (RoadNet.Edge e : net.edges) {
            for (int i = 0; i < e.n(); i++) {
                if (e.kind[i] != 0) {
                    continue;
                }

                total++;
                double d = e.top(i) - t.surface((int)Math.floor(e.xs[i]), (int)Math.floor(e.zs[i]));
                if (d > 6.0) {
                    high++;
                }

                if (d < -8.0) {
                    deep++;
                }

                if (d > worstUp) {
                    worstUp = d;
                    upAt = where(net, e, i);
                }

                if (d < worstDown) {
                    worstDown = d;
                    downAt = where(net, e, i);
                }
            }
        }

        say("РЕЛЬЕФ точек %d, выше земли на 6+ %d, глубже 8 %d; выше всего %.1f %s; глубже всего %.1f %s", total, high, deep, worstUp, upAt, worstDown, downAt);
        for (RoadNet.Edge e : net.edges) {
            for (int i = 0; i < e.n(); i++) {
                int j = i;
                double w = 0.0;
                while (j < e.n() && e.kind[j] == 0 && e.top(j) - t.surface((int)Math.floor(e.xs[j]), (int)Math.floor(e.zs[j])) > 6.0) {
                    w = Math.max(w, e.top(j) - t.surface((int)Math.floor(e.xs[j]), (int)Math.floor(e.zs[j])));
                    j++;
                }

                if (j - i > 3) {
                    say("  насыпь %d бл, до %.1f над землёй %s", j - i, w, where(net, e, i));
                    i = j;
                }
            }
        }

        near(net);
        blocked(net);
        if (MetroService.line() == null) {
            say("МЕТРО не построено: %s", m.failure);
        } else {
            List<String> q = MetroService.debugProblems();
            say("МЕТРО станций %d, пересечений %d", MetroService.line().stations.length, q.size());
            for (String s : q.subList(0, Math.min(8, q.size()))) {
                say("  %s", s);
            }
        }

        say("ЭЛЕКТРИЧКА %s %s", r.planned ? "спланирована" : "НЕТ", r.failure);
        if (RailService.line() != null) {
            say("  %s", com.mavmavcat.domkredit.rail.RailSpans.describe());
            railRelief(t);
        }

        map(server, net);
    }

    /** Где путь идёт высоко над землёй или глубоко в ней (без реки, ущелья, тоннеля). */
    private static void railRelief(RoadTerrain t) {
        com.mavmavcat.domkredit.rail.RailRoute q = RailService.line().route;
        int from = -1;
        double w = 0.0;
        for (int i = 0; i <= q.n; i++) {
            double d = 0.0;
            if (i < q.n && Math.abs(i - q.river) > q.riverWidth / 2.0 + 14.0 && Math.abs(i - q.gorge) > q.gorgeWidth / 2.0 && (i < q.tunnelFrom || i > q.tunnelTo) && !com.mavmavcat.domkredit.rail.RailSpans.debugOn(i)) {
                int x = (int)Math.floor(q.x[i]);
                int z = (int)Math.floor(q.z[i]);
                d = q.y[i] - (t.surface(x, z) - t.depth(x, z));
            }

            boolean big = Math.abs(d) > 12.0;
            if (big && from >= 0 && d * w > 0.0) {
                w = Math.abs(d) > Math.abs(w) ? d : w;
            } else {
                if (from >= 0 && i - from >= 4) {
                    say("  путь %s: %d бл, до %.0f, с=%d (%.0f,%.0f)", w > 0.0 ? "насыпь" : "выемка", i - from, w, from, q.x[from], q.z[from]);
                }

                from = big ? i : -1;
                w = big ? d : 0.0;
            }
        }
    }

    private static String where(RoadNet net, RoadNet.Edge e, int i) {
        RoadNet.Node a = net.node(e.a);
        RoadNet.Node b = net.node(e.b);
        return String.format(Locale.ROOT, "(%.0f,%.0f дорога %d %s→%s точка %d/%d)", e.xs[i], e.zs[i], e.id, name(a), name(b), i, e.n());
    }

    private static String name(RoadNet.Node n) {
        return n == null ? "?" : n.type + ":" + n.name;
    }

    /** Две дороги вплотную на разной высоте — та самая «дорога на столбе рядом с дорогой». */
    /** Две дороги, которые дальше развилки идут почти по одной линии. */
    private static void twins(RoadNet net) {
        int runs = 0;
        int points = 0;
        for (RoadNet.Edge e : net.edges) {
            for (RoadNet.Edge f : net.edges) {
                if (f.id <= e.id) {
                    continue;
                }

                int from = -1;
                for (int i = 0; i <= e.n(); i++) {
                    double best = 99.0;
                    for (int k = 0; i < e.n() && k < f.n(); k++) {
                        if (Math.abs(f.xs[k] - e.xs[i]) < best) {
                            best = Math.min(best, Math.hypot(f.xs[k] - e.xs[i], f.zs[k] - e.zs[i]));
                        }
                    }

                    boolean hit = i < e.n() && best < (e.width() + f.width()) / 2.0 + 3.0;
                    if (hit && from < 0) {
                        from = i;
                    } else if (!hit && from >= 0) {
                        if (i - from > 36) {
                            runs++;
                            points += i - from;
                            say("  рядом идут %s — ещё %d точек, вторая: %s", where(net, e, from), i - from, where(net, f, 0));
                        }

                        from = -1;
                    }
                }
            }
        }

        say("ДВОЙНИКИ: отрезков %d, точек %d", runs, points);
    }

    /** Обычные дороги, задевающие трассу до границы: на её высоте, над ней мостом, под ней — или ни то ни другое. */
    private static void highway(RoadNet net) {
        int same = 0;
        int over = 0;
        int solid = 0;
        int under = 0;
        int bad = 0;
        for (RoadNet.Edge e : net.edges) {
            for (int i = 0; i < e.n(); i++) {
                if (e.kind[i] == 3) {
                    continue;
                }

                double best = 4.0 + e.width() / 2.0;
                double top = Double.NaN;
                for (RoadNet.Edge f : net.edges) {
                    for (int k = 0; k < f.n(); k++) {
                        if (f.kind[k] == 3 && Math.abs(f.xs[k] - e.xs[i]) < best && Math.hypot(f.xs[k] - e.xs[i], f.zs[k] - e.zs[i]) < best) {
                            best = Math.hypot(f.xs[k] - e.xs[i], f.zs[k] - e.zs[i]);
                            top = f.top(k);
                        }
                    }
                }

                if (Double.isNaN(top)) {
                    continue;
                }

                double dh = e.top(i) - top;
                if (Math.abs(dh) <= 1.0) {
                    same++;
                } else if (dh >= 5.0) {
                    over++;
                    if (e.kind[i] == 0 && solid++ % 8 == 0) {
                        say("  над трассой насыпью: %s, выше на %.1f", where(net, e, i), dh);
                    }
                } else if (dh <= -8.0) {
                    under++;
                } else if (bad++ % 8 == 0) {
                    say("  задевает трассу: %s, выше на %.1f%s", where(net, e, i), dh, rail((int)Math.floor(e.xs[i]), (int)Math.floor(e.zs[i])));
                }
            }
        }

        say("ТРАССА и обычные дороги: вровень %d, над ней %d (насыпью %d), под ней %d, задевает %d", same, over, solid, under, bad);
    }

    private static void near(RoadNet net) {
        int hits = 0;
        String at = "";
        double worst = 0.0;
        for (int a = 0; a < net.edges.size(); a++) {
            RoadNet.Edge e = net.edges.get(a);
            for (int b = a + 1; b < net.edges.size(); b++) {
                RoadNet.Edge f = net.edges.get(b);
                double lim = (e.width() + f.width()) / 2.0 + 1.0;
                for (int i = 0; i < e.n(); i += 2) {
                    double best = lim * lim;
                    int bk = -1;
                    for (int k = 0; k < f.n(); k += 2) {
                        double dx = e.xs[i] - f.xs[k];
                        double dz = e.zs[i] - f.zs[k];
                        double d = dx * dx + dz * dz;
                        if (d < best) {
                            best = d;
                            bk = k;
                        }
                    }

                    if (bk >= 0 && e.kind[i] == 0 && f.kind[bk] == 0) {
                        double dh = Math.abs(e.top(i) - f.top(bk));
                        if (dh > 1.5) {
                            hits++;
                            if (dh > worst) {
                                worst = dh;
                                at = where(net, e, i) + " и " + where(net, f, bk);
                            }
                        }
                    }
                }
            }
        }

        say("РЯДОМ на разной высоте точек %d, худшее %.1f %s", hits, worst, at);
        highway(net);
        twins(net);
        hits = 0;
        worst = 0.0;
        at = "";
        for (RoadNet.Edge e : net.edges) {
            double lim = e.width() + 1.0;
            int was = hits;
            for (int i = 0; i < e.n(); i++) {
                for (int k = i + 16; k < e.n(); k++) {
                    if (e.kind[i] == 0 && e.kind[k] == 0 && Math.hypot(e.xs[i] - e.xs[k], e.zs[i] - e.zs[k]) < lim) {
                        double dh = Math.abs(e.top(i) - e.top(k));
                        if (dh <= 1.0) {
                            continue;
                        }

                        hits++;
                        if (dh >= worst) {
                            worst = dh;
                            at = where(net, e, i) + " и точка " + k;
                        }
                    }
                }
            }

            if (hits > was) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < e.n(); i += 4) {
                    sb.append(' ').append(Math.round(e.xs[i])).append(',').append(Math.round(e.zs[i])).append('@').append(e.top(i));
                }

                say("  линия %s:%s", where(net, e, 0), sb);
            }
        }

        say("САМА НА СЕБЯ дорога наползает: пар точек %d, худшая высота %.1f %s", hits, worst, at);
        for (String id : System.getProperty("dkm.audit.dump", "").split(",")) {
            RoadNet.Edge e = id.isBlank() ? null : net.edge(Integer.parseInt(id.trim()));
            for (int i = 0; e != null && i < e.n(); i += e.n() <= 150 ? 1 : 5) {
                say("  точка %s высота %.1f вид %d%s%s", where(net, e, i), e.top(i), e.kind[i], rail((int)Math.floor(e.xs[i]), (int)Math.floor(e.zs[i])),
                    com.mavmavcat.domkredit.road.RoadBuilder.debugCell(net, (int)Math.floor(e.xs[i]), (int)Math.floor(e.zs[i])));
            }
        }
    }

    /** Карта проекта: рельеф не рисуем (долго), дороги по видам, метро, места. */
    private static void map(MinecraftServer server, RoadNet net) {
        int s = 2;
        int half = 900;
        BufferedImage im = new BufferedImage(2 * half / s, 2 * half / s, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < im.getWidth(); x++) {
            for (int z = 0; z < im.getHeight(); z++) {
                im.setRGB(x, z, 0xF2F2EC);
            }
        }

        if (MetroService.line() != null) {
            var l = MetroService.line();
            for (int k = 0; k < l.n; k++) {
                dot(im, l.cx[k], l.cz[k], net, half, s, 0xD04040, 2);
            }

            for (var st : l.stations) {
                for (int u = -34; u <= 34; u++) {
                    for (int v = -10; v <= 10; v++) {
                        dot(im, st.wx(u, v), st.wz(u, v), net, half, s, 0xF0A0A0, 0);
                    }
                }
            }
        }

        if (RailService.line() != null) {
            var rt = RailService.line().route;
            for (int k = 0; k < rt.length; k += 2) {
                double[] c = rt.at(k);
                dot(im, c[0], c[2], net, half, s, 0x207030, 2);
            }
        }

        for (RoadNet.Edge e : net.edges) {
            int col = e.cls == 0 ? 0x303030 : (e.cls == 1 ? 0x5060A0 : 0xA08040);
            for (int i = 0; i < e.n(); i++) {
                dot(im, e.xs[i], e.zs[i], net, half, s, e.kind[i] == 0 ? col : 0x40B0E0, 1);
            }
        }

        for (RoadNet.Node n : net.nodes) {
            dot(im, n.x, n.z, net, half, s, n.type == 8 ? 0xFF8000 : 0x8000FF, 2);
        }

        try {
            javax.imageio.ImageIO.write(im, "png", new File("audit_plan.png"));
        } catch (java.io.IOException e) {
            say("карта не записана: %s", e);
        }
    }

    private static void dot(BufferedImage im, double x, double z, RoadNet net, int half, int s, int rgb, int r) {
        int px = (int)Math.floor((x - net.hubX + half) / s);
        int pz = (int)Math.floor((z - net.hubZ + half) / s);
        for (int a = -r / 2; a <= r / 2; a++) {
            for (int b = -r / 2; b <= r / 2; b++) {
                if (px + a >= 0 && pz + b >= 0 && px + a < im.getWidth() && pz + b < im.getHeight()) {
                    im.setRGB(px + a, pz + b, rgb);
                }
            }
        }
    }

    // ===================== настоящие блоки =====================

    /** Едем по всем развилкам и концам дорог, строим всё вокруг и смотрим, лежит ли асфальт там, где должен. */
    private static void physical(MinecraftServer server) {
        RoadNet net = RoadNet.get(server);
        ServerLevel level = server.overworld();
        if (spot < 0) {
            for (RoadNet.Node n : net.nodes) {
                SPOTS.add(new int[]{n.x, n.z, n.id});
            }

            spot = 0;
        }

        if (spot < SPOTS.size()) {
            int[] s = SPOTS.get(spot++);
            for (int ox = -1; ox <= 1; ox++) {
                for (int oz = -1; oz <= 1; oz++) {
                    RoadService.buildAround(server, s[0] + ox * 32, s[1] + oz * 32);
                }
            }

            RoadNet.Node n = net.node(s[2]);
            check(level, net, n);
            return;
        }

        if (spot == SPOTS.size()) {
            spot++;
            say("АСФАЛЬТ у узлов: точек %d, без асфальта %d", seen, bad);
        }

        int[] city = RailService.debugProgress(server);
        boolean metro = MetroService.line() == null || MetroService.open(server);
        long sec = (System.currentTimeMillis() - since) / 1000L;
        if (city[0] >= city[1] && metro || sec > Long.getLong("dkm.audit.max", 900L)) {
            say("СТРОЙКА электричка и город %d/%d, метро открыто %s", city[0], city[1], metro);
            for (String l : com.mavmavcat.domkredit.rail.CityBuilder.audit(level)) {
                say("ГОРОД %s", l);
            }

            // трасса вдоль путей строится вместе с ними — её асфальт проверяем в конце
            int all = 0;
            int none = 0;
            String at = "";
            for (RoadNet.Edge e : net.edges) {
                for (int i = 0; i < e.n(); i++) {
                    int x = (int)Math.floor(e.xs[i]);
                    int z = (int)Math.floor(e.zs[i]);
                    if (e.kind[i] == 3 && RailService.debugBuilt(server, x >> 4, z >> 4)) {
                        all++;
                        level.getChunk(x >> 4, z >> 4);
                        if (!surface(level, x, z, e.top(i))) {
                            none++;
                            at += none <= 6 ? " " + where(net, e, i) : "";
                        }
                    }
                }
            }

            say("ТРАССА после стройки: точек %d, без полотна %d%s", all, none, at);
            cityPicture(level, 400, "audit_city.png");
            done(server);
        } else if (server.getTickCount() % 400 == 0) {
            say("стройка %d/%d, метро %d%%, прошло %d с", city[0], city[1], MetroService.progress(server), sec);
        }
    }

    private static void check(ServerLevel level, RoadNet net, RoadNet.Node n) {
        for (RoadNet.Edge e : net.edges) {
            if (e.a != n.id && e.b != n.id) {
                continue;
            }

            boolean start = e.a == n.id;
            int gap = 0;
            int miss = 0;
            int first = -1;
            for (int q = 0; q < Math.min(e.n(), 40); q++) {
                int i = start ? q : e.n() - 1 - q;
                if (e.kind[i] != 0 || Math.hypot(e.xs[i] - net.hubX, e.zs[i] - net.hubZ) < 16.0) {
                    continue;
                }

                int x = (int)Math.floor(e.xs[i]);
                int z = (int)Math.floor(e.zs[i]);
                if (!net.built.contains(ChunkPos.asLong(x >> 4, z >> 4))) {
                    continue;
                }

                gap++;
                if (!surface(level, x, z, e.top(i))) {
                    miss++;
                    if (first < 0) {
                        first = i;
                    }
                }
            }

            seen += gap;
            bad += miss;
            if (miss > 0 && Boolean.getBoolean("dkm.audit.points")) {
                StringBuilder sb = new StringBuilder();
                for (int q = 0; q < Math.min(e.n(), 40); q++) {
                    int i = start ? q : e.n() - 1 - q;
                    int x = (int)Math.floor(e.xs[i]);
                    int z = (int)Math.floor(e.zs[i]);
                    if (e.kind[i] == 0 && net.built.contains(ChunkPos.asLong(x >> 4, z >> 4)) && !surface(level, x, z, e.top(i))) {
                        int hy = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
                        sb.append(String.format(" %d(%d,%d h%.1f земля %d %s%s)", i, x, z, e.top(i), hy, level.getBlockState(new BlockPos(x, hy, z)).getBlock().getName().getString(),
                            (com.mavmavcat.domkredit.road.Zones.protectedAt(x, (int)e.top(i) - 1, z) ? " зона" : "")
                                + (MetroService.guarded(x, (int)e.top(i) - 1, z) ? " метро" : "")
                                + (RailService.railGuard(x, (int)e.top(i) - 1, z) ? " путь" : "") + RailService.debugAt(x, z)));
                    }
                }

                say("  точки дороги %d (вид %d):%s", e.id, e.cls, sb);
            }

            if (miss > 0) {
                int x = (int)Math.floor(e.xs[first]);
                int z = (int)Math.floor(e.zs[first]);
                BlockPos q = BlockPos.containing(x, e.top(first) - 0.75, z);
                say("  нет асфальта: %d из %d, %s высота %.1f, там %s / %s", miss, gap, where(net, e, first), e.top(first), level.getBlockState(q).getBlock(), level.getBlockState(q.above()).getBlock());
            }
        }
    }

    private static boolean surface(ServerLevel level, int x, int z, double top) {
        for (int y = (int)Math.floor(top) + 1; y >= (int)Math.floor(top) - 2; y--) {
            BlockState s = level.getBlockState(new BlockPos(x, y, z));
            if (com.mavmavcat.domkredit.road.RoadBuilder.asphalt(s)) {
                return true;
            }
        }

        return false;
    }

    /** Город сверху: цвет карты с тенью по высоте — видно улицы, крыши, дыры. */
    private static void cityPicture(ServerLevel level, int above, String file) {
        int[] box = com.mavmavcat.domkredit.rail.CityBuilder.worldBox();
        if (box == null) {
            return;
        }

        int k = above < 20 ? 6 : 3;
        int feet = (int)Math.floor(com.mavmavcat.domkredit.rail.CityLife.point(0.0, 60.0, 0.0).y);
        BufferedImage im = new BufferedImage((box[2] - box[0] + 1) * k, (box[3] - box[1] + 1) * k, BufferedImage.TYPE_INT_RGB);
        for (int x = box[0]; x <= box[2]; x++) {
            int last = Integer.MIN_VALUE;
            for (int z = box[1]; z <= box[3]; z++) {
                LevelChunk c = level.getChunk(x >> 4, z >> 4);
                int y = Math.min(c.getHeight(Types.WORLD_SURFACE, x & 15, z & 15), feet + above - 1);
                BlockPos p = new BlockPos(x, y, z);
                BlockState s = c.getBlockState(p);
                while (s.getMapColor(level, p) == MapColor.NONE && p.getY() > level.getMinY()) {
                    p = p.below();
                    s = c.getBlockState(p);
                }

                MapColor.Brightness b = last == Integer.MIN_VALUE || p.getY() == last ? MapColor.Brightness.NORMAL : (p.getY() > last ? MapColor.Brightness.HIGH : MapColor.Brightness.LOW);
                last = p.getY();
                int rgb = s.is(Blocks.WATER) ? 0x4060E0 : s.getMapColor(level, p).calculateARGBColor(b);
                for (int a = 0; a < k; a++) {
                    for (int d = 0; d < k; d++) {
                        im.setRGB((x - box[0]) * k + a, (z - box[1]) * k + d, rgb & 0xFFFFFF);
                    }
                }
            }
        }

        try {
            javax.imageio.ImageIO.write(im, "png", new File(file));
        } catch (java.io.IOException e) {
            say("город не записан: %s", e);
        }
    }
}

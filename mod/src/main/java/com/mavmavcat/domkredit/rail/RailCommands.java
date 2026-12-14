package com.mavmavcat.domkredit.rail;

import com.mavmavcat.domkredit.power.DtekService;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import java.util.ArrayList;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.phys.Vec3;

public final class RailCommands {
    private RailCommands() {
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, env) -> register(dispatcher));
    }

    private static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(
            Commands.literal("dkrail")
                .requires(src -> src.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
                .then(Commands.literal("status").executes(RailCommands::status))
                .then(
                    Commands.literal("run")
                        .executes(c -> run(c, 0, 20))
                        .then(
                            Commands.argument("dir", IntegerArgumentType.integer(0, 1))
                                .executes(c -> run(c, IntegerArgumentType.getInteger(c, "dir"), 20))
                                .then(
                                    Commands.argument("sec", IntegerArgumentType.integer(0, 600))
                                        .executes(c -> run(c, IntegerArgumentType.getInteger(c, "dir"), IntegerArgumentType.getInteger(c, "sec")))
                                )
                        )
                )
                .then(Commands.literal("inspector").executes(c -> call(c, true)))
                .then(Commands.literal("vendor").executes(c -> call(c, false)))
                .then(Commands.literal("ticket").then(Commands.argument("type", IntegerArgumentType.integer(0, 3)).executes(RailCommands::ticket)))
                .then(Commands.literal("tp").then(Commands.argument("stop", IntegerArgumentType.integer(0, 9)).executes(RailCommands::tp)))
                .then(
                    Commands.literal("blackout")
                        .then(Commands.literal("on").executes(c -> blackout(c, true)))
                        .then(Commands.literal("off").executes(c -> blackout(c, false)))
                )
                .then(Commands.literal("passport").executes(c -> docs(c, -1)))
                .then(
                    Commands.literal("visa")
                        .then(Commands.argument("type", IntegerArgumentType.integer(0, 1)).executes(c -> docs(c, IntegerArgumentType.getInteger(c, "type"))))
                )
                .then(Commands.literal("docs").then(Commands.literal("reset").executes(RailCommands::docsReset)))
                .then(
                    Commands.literal("visafree")
                        .then(Commands.literal("on").executes(c -> visaFree(c, true)))
                        .then(Commands.literal("off").executes(c -> visaFree(c, false)))
                )
                .then(
                    Commands.literal("relations")
                        .then(Commands.literal("event").then(Commands.argument("n", IntegerArgumentType.integer(0, 99)).executes(RailCommands::event)))
                        .then(Commands.literal("set").then(Commands.argument("value", IntegerArgumentType.integer(0, 100)).executes(RailCommands::relations)))
                )
                .then(Commands.literal("rate").then(Commands.argument("copper", DoubleArgumentType.doubleArg(0.1, 100.0)).executes(RailCommands::rate)))
                .then(Commands.literal("city").executes(RailCommands::city))
                .then(Commands.literal("skipdays").then(Commands.argument("days", IntegerArgumentType.integer(1, 60)).executes(RailCommands::skip)))
                .then(Commands.literal("search").executes(RailCommands::search))
        );
    }

    private static int status(CommandContext<CommandSourceStack> c) {
        RailLine l = RailService.line();
        if (l == null) {
            c.getSource()
                .sendSuccess(() -> Component.literal("Электричка: путь не спланирован (" + RailNet.get(c.getSource().getServer()).failure + ")"), false);
            return 0;
        }

        long now = c.getSource().getServer().overworld().getGameTime();
        StringBuilder sb = new StringBuilder("Электричка: построено " + RailService.progress(c.getSource().getServer()) + "%, рейсов " + l.runs.size());

        for (RailRun r : l.runs.values()) {
            sb.append("\n №")
                .append(r.id)
                .append(r.dir == 0 ? " туда" : " обратно")
                .append(r.cancelled ? " отменён" : "")
                .append(r.halted ? " стоит (свет)" : "")
                .append(String.format(" %.0f бл, %.1f бл/с", r.d(now), r.v(now)));
        }

        c.getSource().sendSuccess(() -> Component.literal(sb.toString()), false);
        return 1;
    }

    private static int run(CommandContext<CommandSourceStack> c, int dir, int sec) {
        int id = RailService.debugRun(c.getSource().getServer(), dir, sec);
        c.getSource()
            .sendSuccess(
                () -> Component.literal(id < 0 ? "Путь не готов" : "Рейс №" + id + (dir == 0 ? " туда" : " обратно") + " — отправление через " + sec + " с"),
                false
            );
        return id < 0 ? 0 : 1;
    }

    private static int call(CommandContext<CommandSourceStack> c, boolean inspector) {
        ServerPlayer p = c.getSource().getPlayer();
        String why = p == null ? "нужен игрок" : RailNpcs.debugCall(p, inspector);
        c.getSource().sendSuccess(() -> Component.literal(why == null ? (inspector ? "Контролёр идёт по вагону" : "Продавец идёт по вагону") : why), false);
        return why == null ? 1 : 0;
    }

    private static int ticket(CommandContext<CommandSourceStack> c) {
        ServerPlayer p = c.getSource().getPlayer();
        if (p == null) {
            return 0;
        }

        int type = IntegerArgumentType.getInteger(c, "type");
        RailTickets d = RailTickets.get(c.getSource().getServer());
        RailTickets.Ticket t = new RailTickets.Ticket();
        t.type = type;
        t.bought = p.level().getGameTime();
        t.until = t.bought + 24000L * (type == 3 ? RailConfig.get().passDays : (type == 2 ? 7 : 1));
        t.trips = type == 3 ? -1 : (type == 2 ? 2 : 1);
        d.tickets.computeIfAbsent(p.getUUID(), k -> new ArrayList<>()).add(t);
        d.setDirty();
        c.getSource().sendSuccess(() -> Component.literal("Выдан билет: " + RailTickets.TITLES[type]), false);
        return 1;
    }

    private static int tp(CommandContext<CommandSourceStack> c) {
        ServerPlayer p = c.getSource().getPlayer();
        RailLine l = RailService.line();
        if (p != null && l != null) {
            int i = Math.min(l.route.stops.length - 1, IntegerArgumentType.getInteger(c, "stop"));
            RailRoute.Stop st = l.route.stops[i];
            double[] a = l.route.at(st.s());
            double[] f = l.route.dir(st.s());
            double v = 7.0;
            p.teleportTo(a[0] - f[1] * v, RailBuilder.platSurface(a[1]) + 0.05, a[2] + f[0] * v);
            c.getSource().sendSuccess(() -> Component.literal("На платформе «" + st.name() + "»"), false);
            return 1;
        } else {
            return 0;
        }
    }

    private static int docs(CommandContext<CommandSourceStack> c, int visa) {
        ServerPlayer p = c.getSource().getPlayer();
        if (p == null) {
            return 0;
        }

        Travel.debugGrant(p, visa);
        c.getSource().sendSuccess(() -> Component.literal("Выдан загранпаспорт" + (visa >= 0 ? " и " + Travel.VISA_NAME[visa] + " виза" : "")), false);
        return 1;
    }

    private static int docsReset(CommandContext<CommandSourceStack> c) {
        ServerPlayer p = c.getSource().getPlayer();
        if (p == null) {
            return 0;
        }

        Travel.debugReset(p);
        c.getSource().sendSuccess(() -> Component.literal("Документы сброшены"), false);
        return 1;
    }

    private static int visaFree(CommandContext<CommandSourceStack> c, boolean on) {
        Country co = Country.get(c.getSource().getServer());
        co.visaFree = on;
        co.setDirty();
        c.getSource().sendSuccess(() -> Component.literal(on ? "Безвиз действует" : "Безвиз приостановлен"), false);
        return 1;
    }

    private static int event(CommandContext<CommandSourceStack> c) {
        int n = IntegerArgumentType.getInteger(c, "n");
        Relations.debugNow(c.getSource().getServer(), n);
        Country co = Country.get(c.getSource().getServer());
        c.getSource()
            .sendSuccess(
                () -> Component.literal(
                    "Событие №"
                        + n % Relations.TYPES.size()
                        + " объявлено официально: отношения "
                        + co.relations
                        + ", курс "
                        + Country.fmt(co.rate)
                        + ", безвиз "
                        + (co.visaFree ? "да" : "нет")
                        + " (смена режима — через "
                        + RailConfig.get().regimeDelayDays
                        + " дн.: /dkrail skipdays)"
                ),
                false
            );
        return 1;
    }

    private static int skip(CommandContext<CommandSourceStack> c) {
        int days = IntegerArgumentType.getInteger(c, "days");
        Travel.skipDays(c.getSource().getServer(), days);
        c.getSource().sendSuccess(() -> Component.literal("Пропущено игровых дней: " + days), false);
        return 1;
    }

    private static int search(CommandContext<CommandSourceStack> c) {
        ServerPlayer p = c.getSource().getPlayer();
        if (p == null) {
            return 0;
        }

        String res = RailBorder.debugSearch(p);
        c.getSource().sendSuccess(() -> Component.literal("Досмотр: " + res), false);
        return 1;
    }

    private static int relations(CommandContext<CommandSourceStack> c) {
        Country co = Country.get(c.getSource().getServer());
        co.relations = IntegerArgumentType.getInteger(c, "value");
        co.setDirty();
        c.getSource().sendSuccess(() -> Component.literal("Отношения: " + co.relations), false);
        return 1;
    }

    private static int rate(CommandContext<CommandSourceStack> c) {
        Country co = Country.get(c.getSource().getServer());
        co.rate = DoubleArgumentType.getDouble(c, "copper");
        co.setDirty();
        c.getSource().sendSuccess(() -> Component.literal("Курс: " + Country.fmt(co.rate) + " меди за талер"), false);
        return 1;
    }

    private static int city(CommandContext<CommandSourceStack> c) {
        ServerPlayer p = c.getSource().getPlayer();
        Vec3 at = CityLife.point(0.0, 58.0, 0.1);
        if (p != null && at != null) {
            p.teleportTo(at.x, at.y, at.z);
            c.getSource().sendSuccess(() -> Component.literal("Привокзальная площадь, " + RailConfig.get().foreignCity), false);
            return 1;
        } else {
            return 0;
        }
    }

    private static int blackout(CommandContext<CommandSourceStack> c, boolean on) {
        MinecraftServer server = c.getSource().getServer();
        if (on) {
            DtekService.debugAnnounce(server, 1);
            DtekService.debugShift(server, 2L);
        } else {
            DtekService.debugClear(server);
        }

        c.getSource().sendSuccess(() -> Component.literal(on ? "Свет отключён (ДТЕК)" : "Свет включён"), false);
        return 1;
    }
}

package com.mavmavcat.domkredit.war;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.Permissions;

/** /война (она же /war): начать, помирить, поднять налёт. Работает у хозяина мира без читов и у операторов сервера. */
public final class WarCommands {
    private static final String[] KINDS = {"шахеды", "осы", "крылатые", "бомбы", "баллистика", "кассетные"};
    private static final String[] KINDS_EN = {"shahed", "jet", "cruise", "glide", "ballistic", "cluster"};

    private WarCommands() {
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register((d, registry, env) -> {
            d.register(root("война", true));
            d.register(root("war", false));
            d.register(root("dkwar", false));
            d.register(office("президент", "вкл", "выкл", "статус"));
            d.register(office("president", "on", "off", "status"));
        });
    }

    /** /президент вкл — вступить в должность сразу, выкл — уйти с поста. */
    private static LiteralArgumentBuilder<CommandSourceStack> office(String name, String on, String off, String status) {
        var root = Commands.literal(name).requires(WarCommands::allowed).executes(c -> rule(c, 0));
        root.then(Commands.literal(on).executes(c -> rule(c, 1)));
        root.then(Commands.literal(off).executes(c -> rule(c, 2)));
        root.then(Commands.literal(status).executes(c -> rule(c, 0)));
        return root;
    }

    private static int rule(CommandContext<CommandSourceStack> c, int op) {
        net.minecraft.server.level.ServerPlayer p = c.getSource().getPlayer();
        String s = p == null ? "Президентом может стать только игрок." : com.mavmavcat.domkredit.law.President.command(p, op);
        c.getSource().sendSuccess(() -> Component.literal(s), false);
        return 1;
    }

    private static boolean allowed(CommandSourceStack src) {
        return src.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER) || src.getPlayer() != null && src.getServer().isSingleplayerOwner(src.getPlayer().nameAndId());
    }

    private static LiteralArgumentBuilder<CommandSourceStack> root(String name, boolean ru) {
        var root = Commands.literal(name).requires(WarCommands::allowed).executes(c -> run(c, "status", 0, null));
        root.then(Commands.literal(ru ? "статус" : "status").executes(c -> run(c, "status", 0, null)));
        String[][] who = {{"ссора", "quarrel"}, {"ультиматум", "ultimatum"}, {"начать", "start"}};
        for (String[] w : who) {
            // кто начинает; если не сказано — Штайнбург
            root.then(
                Commands.literal(ru ? w[0] : w[1]).executes(c -> run(c, w[1], 1, null))
                    .then(Commands.literal(ru ? "кредитоград" : "home").executes(c -> run(c, w[1], 0, null)))
                    .then(Commands.literal(ru ? "штайнбург" : "foreign").executes(c -> run(c, w[1], 1, null)))
            );
        }

        root.then(Commands.literal(ru ? "перемирие" : "truce").executes(c -> run(c, "truce", 0, null)));
        root.then(Commands.literal(ru ? "переговоры" : "meet").executes(c -> run(c, "meet", 0, null)));
        root.then(Commands.literal(ru ? "мир" : "stop").executes(c -> run(c, "stop", 0, null)));
        if (ru) {
            // без «ё» тоже понимаем
            root.then(wave("налет", true));
        }

        return root.then(wave(ru ? "налёт" : "wave", ru));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> wave(String name, boolean ru) {
        var wave = Commands.literal(name).executes(c -> run(c, "wave", -1, null));
        for (int i = 0; i < KINDS.length; i++) {
            Kind k = Kind.of(i);
            wave.then(Commands.literal(ru ? KINDS[i] : KINDS_EN[i]).executes(c -> run(c, "wave", -1, k)));
        }

        wave.then(Commands.literal(ru ? "массированный" : "salvo").executes(c -> run(c, "salvo", -1, null)));
        return wave;
    }

    private static int run(CommandContext<CommandSourceStack> c, String op, int side, Kind kind) {
        String s = WarService.debug(c.getSource().getServer(), op, side, kind);
        c.getSource().sendSuccess(() -> Component.literal(s), false);
        return 1;
    }
}

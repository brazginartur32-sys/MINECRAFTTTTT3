package com.mavmavcat.domkredit.war;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.Permissions;

/** /dkwar — для проверки: начать ссору, ультиматум, войну, налёт, перемирие. */
public final class WarCommands {
    private WarCommands() {
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register((d, registry, env) -> register(d));
    }

    private static void register(CommandDispatcher<CommandSourceStack> d) {
        var root = Commands.literal("dkwar").requires(src -> src.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER));
        root.then(Commands.literal("status").executes(c -> run(c, "status", 0, null)));
        for (String op : new String[]{"quarrel", "ultimatum", "start"}) {
            // кто начинает: home — Кредитоград, foreign — Штайнбург
            root.then(
                Commands.literal(op).executes(c -> run(c, op, 1, null)).then(Commands.literal("home").executes(c -> run(c, op, 0, null))).then(Commands.literal("foreign").executes(c -> run(c, op, 1, null)))
            );
        }

        root.then(Commands.literal("truce").executes(c -> run(c, "truce", 0, null)));
        root.then(Commands.literal("stop").executes(c -> run(c, "stop", 0, null)));
        root.then(
            Commands.literal("wave").executes(c -> run(c, "wave", -1, null))
                .then(Commands.argument("kind", IntegerArgumentType.integer(0, 4)).executes(c -> run(c, "wave", -1, Kind.of(IntegerArgumentType.getInteger(c, "kind")))))
        );
        d.register(root);
    }

    private static int run(CommandContext<CommandSourceStack> c, String op, int side, Kind kind) {
        String s = WarService.debug(c.getSource().getServer(), op, side, kind);
        c.getSource().sendSuccess(() -> Component.literal(s), false);
        return 1;
    }
}

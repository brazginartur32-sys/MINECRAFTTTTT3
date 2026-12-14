package com.mavmavcat.domkredit.client;

import com.mavmavcat.domkredit.ModBlocks;
import com.mavmavcat.domkredit.ModItems;
import com.mavmavcat.domkredit.power.Battery;
import java.util.List;
import java.util.Locale;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

@Environment(EnvType.CLIENT)
final class PowerTooltips {
    private PowerTooltips() {
    }

    private static Component gray(String s) {
        return Component.literal(s).withStyle(ChatFormatting.GRAY);
    }

    private static ChatFormatting color(int pct) {
        return pct <= 10 ? ChatFormatting.RED : (pct <= 20 ? ChatFormatting.GOLD : ChatFormatting.GREEN);
    }

    static void add(ItemStack stack, List<Component> lines) {
        if (Battery.isPhone(stack)) {
            int pct = Battery.percent(stack);
            lines.add(Component.literal(pct == 0 ? "Разряжен — поставьте на зарядку" : "Заряд: " + pct + "%").withStyle(color(pct)));
        } else if (Battery.isBank(stack)) {
            int pct = Battery.percent(stack);
            double charges = Battery.get(stack) / 100000.0;
            lines.add(
                Component.literal("Заряд: " + pct + "% (≈ " + String.format(Locale.ROOT, "%.1f", charges).replace('.', ',') + " зарядки телефона)")
                    .withStyle(color(pct))
            );
            lines.add(
                Battery.cable(stack)
                    ? Component.literal("Кабель подключён: заряжает телефон в инвентаре").withStyle(ChatFormatting.AQUA)
                    : gray("Кабель не подключён: ПКМ повербанком или кабель на повербанк")
            );
            lines.add(gray("Зарядить: ПКМ по зарядке в розетке (5 ч)"));
        } else if (stack.is(ModItems.CABLE)) {
            lines.add(gray("Подключает повербанк к телефону прямо в инвентаре:"));
            lines.add(gray("ПКМ повербанком или положите кабель на повербанк."));
        } else if (stack.is(ModItems.CHARGER)) {
            lines.add(gray("ПКМ по розетке — вставить. Потом ПКМ телефоном"));
            lines.add(gray("или повербанком — положить на зарядку."));
        } else if (stack.is(ModBlocks.SOCKET_ITEM)) {
            lines.add(gray("Ставится на стену в доме. Ток есть, пока оплачена"));
            lines.add(gray("коммуналка и нет отключений ДТЕК."));
        } else {
            if (stack.is(ModBlocks.ROUTER_ITEM)) {
                lines.add(gray("Wi-Fi примерно на 24 блока вокруг."));
                lines.add(gray("Подключается к розетке кабелем (до 4 блоков)."));
            }
        }
    }
}

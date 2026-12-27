package com.mavmavcat.domkredit.item;

import com.mavmavcat.domkredit.war.WarService;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** ПЗРК «Игла»: одна ракета. Навести на шахед, дрон или крылатую ракету — и нажать «использовать». */
public class IglaItem extends Item {
    public IglaItem(Item.Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (level instanceof ServerLevel sl && player instanceof ServerPlayer p) {
            ItemStack stack = p.getItemInHand(hand);
            String why = WarService.igla(p);
            if (why != null) {
                p.displayClientMessage(Component.literal(why).withStyle(ChatFormatting.YELLOW), true);
                p.getCooldowns().addCooldown(stack, 12);
                return InteractionResult.FAIL;
            }

            Vec3 back = p.getEyePosition().subtract(p.getViewVector(1.0F).scale(1.2));
            sl.sendParticles(ParticleTypes.CLOUD, back.x, back.y, back.z, 24, 0.3, 0.3, 0.3, 0.12);
            sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, back.x, back.y, back.z, 8, 0.2, 0.2, 0.2, 0.04);
            if (!p.isCreative()) {
                stack.shrink(1);
            }

            p.displayClientMessage(Component.literal("Пуск!").withStyle(ChatFormatting.GREEN), true);
        }

        return InteractionResult.SUCCESS;
    }
}

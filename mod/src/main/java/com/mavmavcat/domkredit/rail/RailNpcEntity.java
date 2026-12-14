package com.mavmavcat.domkredit.rail;

import com.mavmavcat.domkredit.ModEntities;
import com.mavmavcat.domkredit.entity.ModNpc;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

public class RailNpcEntity extends ModNpc {
    public static Consumer<RailNpcEntity> clientOpen = e -> {};

    public RailNpcEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.setNoAi(true);
        this.setInvulnerable(true);
        this.setPersistenceRequired();
    }

    @Override
    protected boolean follows() {
        return false;
    }

    @Override
    protected void serverTick(ServerPlayer p, double dist) {
    }

    @Override
    protected MutableComponent speakerName() {
        EntityType<?> t = this.getType();
        return Component.literal(
            this.vendor() ? "Продавец" : (t == ModEntities.RAIL_BORDER ? "Пограничник" : (t == ModEntities.RAIL_CUSTOMS ? "Таможенник" : "Контролёр"))
        );
    }

    public boolean vendor() {
        return this.getType() == ModEntities.RAIL_VENDOR;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }

        if (this.vendor()) {
            if (this.level().isClientSide()) {
                clientOpen.accept(this);
            }

            return InteractionResult.SUCCESS;
        } else {
            return InteractionResult.PASS;
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double d) {
        return false;
    }
}

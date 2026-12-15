package com.mavmavcat.domkredit.net;

import com.mavmavcat.domkredit.DomKredit;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

/**
 * Часы поездов сервера: time — часы метро (в тиках реального времени), game — игровое время
 * (по нему идёт электричка). Клиент по ним ведёт поезда плавно ({@link com.mavmavcat.domkredit.metro.SmoothClock}).
 */
public record MetroTimePayload(double time, long game) implements CustomPacketPayload {
    public static final Type<MetroTimePayload> TYPE = new Type<>(DomKredit.id("metro_time"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MetroTimePayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.DOUBLE, MetroTimePayload::time, ByteBufCodecs.VAR_LONG, MetroTimePayload::game, MetroTimePayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}

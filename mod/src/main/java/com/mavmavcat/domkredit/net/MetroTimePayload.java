package com.mavmavcat.domkredit.net;

import com.mavmavcat.domkredit.DomKredit;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

/** Часы метро сервера (в тиках): поезда метро идут по реальному времени, а не по игровому. */
public record MetroTimePayload(double time) implements CustomPacketPayload {
    public static final Type<MetroTimePayload> TYPE = new Type<>(DomKredit.id("metro_time"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MetroTimePayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.DOUBLE, MetroTimePayload::time, MetroTimePayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}

package com.mavmavcat.domkredit.net;

import com.mavmavcat.domkredit.DomKredit;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record MetroPayload(byte[] data) implements CustomPacketPayload {
    public static final Type<MetroPayload> TYPE = new Type<>(DomKredit.id("metro"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MetroPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.byteArray(4194304), MetroPayload::data, MetroPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}

package com.mavmavcat.domkredit.net;

import com.mavmavcat.domkredit.DomKredit;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record RoadNetPayload(byte[] data) implements CustomPacketPayload {
    public static final Type<RoadNetPayload> TYPE = new Type<>(DomKredit.id("roads"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RoadNetPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.byteArray(4194304), RoadNetPayload::data, RoadNetPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
